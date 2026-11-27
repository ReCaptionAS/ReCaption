// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL
//
// ReCaption pro PC / Mac: doplňky ke společné vrstvě ios/chiaki/plchiaki.c (spojení a spárování s PS5),
// které potřebuje jen počítač:
//  - dekodér obrazu (FFmpeg, jen H.264 / H.265 v procesoru – na čtení titulků stačí 720p30) a předání snímku
//    do sdílené paměti, odkud ho čte pomocník cteni.py (zdroj „sdilene:<soubor>“) – stejně jako dřív okno chiaki-ng.
// Okno aplikace (pc/src/RemotePlay.kt) dá funkci rp_video_cb přímo knihovně jako video callback (snímky nejdou přes Javu).

#include "plchiaki.h"

#include <libavcodec/avcodec.h>
#include <libavutil/frame.h>

#include <stdlib.h>
#include <stdio.h>
#include <string.h>
#include <time.h>
#ifdef _WIN32
#include <windows.h>
#endif

/** Verze vrstvy pro PC – okno aplikace ji zapíše do Záznamu (ověření, že se načetla správná knihovna). */
int rp_pc_version(void) { return 5; }

/**
 * Hlavička sdílené paměti (32 bajtů) a za ní obraz BGR (3 bajty na bod, řádky bez mezer). [seq] je liché během
 * zápisu a sudé po něm – čtenář si snímek zkopíruje a ověří, že se [seq] mezitím nezměnilo (bez zámků mezi procesy).
 */
typedef struct
{
	char magic[4];        // "RCP1"
	uint32_t w, h;
	uint32_t rezerva;
	volatile uint64_t seq;
	uint64_t cas_ms;
} RpHlavicka;

typedef struct
{
	AVCodecContext *c;
	AVPacket *pkt;
	AVFrame *f;
	uint8_t *cil;
	size_t velikost;
	uint64_t posledni_ms;
	uint32_t odstup_ms;
	volatile uint64_t snimku, dekodovano, chyb;
} RpDekoder;

static uint64_t ted_ms(void)
{
#ifdef _WIN32
	return GetTickCount64();
#else
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return (uint64_t)t.tv_sec * 1000 + (uint64_t)t.tv_nsec / 1000000;
#endif
}

/**
 * Nový dekodér: codec 0 = H.264, 1 = H.265; [cil] = sdílená paměť (hlavička + nejvýš 1920×1080×3), [odstup_ms] = nejkratší
 * odstup zapsaných snímků (čtení titulků víc nepotřebuje, převod barev stojí procesor). NULL = dekodér nejde vytvořit.
 */
RpDekoder *rp_dekoder_novy(int codec, uint8_t *cil, size_t velikost, uint32_t odstup_ms)
{
	if(!cil || velikost < sizeof(RpHlavicka) + 3)
		return NULL;
	const AVCodec *k = avcodec_find_decoder(codec == 1 ? AV_CODEC_ID_HEVC : AV_CODEC_ID_H264);
	if(!k)
		return NULL;
	RpDekoder *d = calloc(1, sizeof(RpDekoder));
	if(!d)
		return NULL;
	d->c = avcodec_alloc_context3(k);
	d->pkt = av_packet_alloc();
	d->f = av_frame_alloc();
	if(!d->c || !d->pkt || !d->f)
		goto chyba;
	d->c->thread_count = 2;
	d->c->flags |= AV_CODEC_FLAG_LOW_DELAY;
	if(avcodec_open2(d->c, k, NULL) < 0)
		goto chyba;
	d->cil = cil;
	d->velikost = velikost;
	d->odstup_ms = odstup_ms;
	RpHlavicka *h = (RpHlavicka *)cil;
	memcpy(h->magic, "RCP1", 4);
	h->w = h->h = 0;
	h->seq = 0;
	return d;
chyba:
	avcodec_free_context(&d->c);
	av_packet_free(&d->pkt);
	av_frame_free(&d->f);
	free(d);
	return NULL;
}

static inline uint8_t orez(int v) { return v < 0 ? 0 : (v > 255 ? 255 : (uint8_t)v); }

/** Snímek YUV 4:2:0 (8 bitů) → BGR do sdílené paměti (BT.709, omezený rozsah – jako obraz z PS5). */
static void zapis(RpDekoder *d, const AVFrame *f)
{
	int w = f->width, hgt = f->height;
	if(f->format != AV_PIX_FMT_YUV420P && f->format != AV_PIX_FMT_YUVJ420P)
		return;
	if((size_t)w * hgt * 3 + sizeof(RpHlavicka) > d->velikost)
		return;
	RpHlavicka *h = (RpHlavicka *)d->cil;
	uint8_t *ven = d->cil + sizeof(RpHlavicka);
	h->seq++;   // liché = zapisuje se
	__sync_synchronize();
	for(int y = 0; y < hgt; y++)
	{
		const uint8_t *Y = f->data[0] + (size_t)y * f->linesize[0];
		const uint8_t *U = f->data[1] + (size_t)(y / 2) * f->linesize[1];
		const uint8_t *V = f->data[2] + (size_t)(y / 2) * f->linesize[2];
		uint8_t *r = ven + (size_t)y * w * 3;
		for(int x = 0; x < w; x++)
		{
			int c = (Y[x] - 16) * 298;
			int u = U[x / 2] - 128, v = V[x / 2] - 128;
			r[0] = orez((c + 541 * u + 128) >> 8);             // B
			r[1] = orez((c - 55 * u - 136 * v + 128) >> 8);    // G
			r[2] = orez((c + 459 * v + 128) >> 8);             // R
			r += 3;
		}
	}
	h->w = (uint32_t)w;
	h->h = (uint32_t)hgt;
	h->cas_ms = ted_ms();
	__sync_synchronize();
	h->seq++;   // sudé = hotovo
}

/** Video callback pro pl_session_create (ctx = RpDekoder). false = vyžádat klíčový snímek. */
bool rp_video_cb(const uint8_t *buf, size_t len, int32_t frames_lost, bool frame_recovered, void *ctx)
{
	(void)frames_lost; (void)frame_recovered;
	RpDekoder *d = ctx;
	if(!d || !buf || !len)
		return true;
	d->snimku++;
	d->pkt->data = (uint8_t *)buf;
	d->pkt->size = (int)len;
	if(avcodec_send_packet(d->c, d->pkt) < 0)
	{
		d->chyb++;
		return false;
	}
	while(avcodec_receive_frame(d->c, d->f) == 0)
	{
		d->dekodovano++;
		uint64_t t = ted_ms();
		if(t - d->posledni_ms >= d->odstup_ms)
		{
			d->posledni_ms = t;
			zapis(d, d->f);
		}
		av_frame_unref(d->f);
	}
	return true;
}

uint64_t rp_dekoder_snimku(RpDekoder *d) { return d ? d->snimku : 0; }
uint64_t rp_dekoder_dekodovano(RpDekoder *d) { return d ? d->dekodovano : 0; }
uint64_t rp_dekoder_chyb(RpDekoder *d) { return d ? d->chyb : 0; }

/** Uvolnit až po pl_session_join (knihovna už callback nevolá). */
void rp_dekoder_free(RpDekoder *d)
{
	if(!d)
		return;
	avcodec_free_context(&d->c);
	av_packet_free(&d->pkt);
	av_frame_free(&d->f);
	free(d);
}

// ---------------- hraní přímo na PC (zkušební): ovladač a zvuk ----------------
//
// PLSession z plchiaki.c má ChiakiSession jako první člen struktury (struct pl_session_t { ChiakiSession session; … }),
// takže ukazatel na PLSession je zároveň ukazatelem na ChiakiSession – vrstvu sdílenou s iPhonem tím netřeba měnit.

#include <chiaki/session.h>
#include <chiaki/controller.h>
#include <opus.h>

static ChiakiSession *relace(PLSession *s) { return (ChiakiSession *)s; }

/**
 * Stav ovladače z PC (XInput / klávesnice v okně aplikace): tlačítka jako ChiakiControllerButton, spouště 0–255,
 * páčky -32768…32767 (osa Y dolů kladná, jako SDL v chiaki-ng). Volá okno aplikace ~250× za sekundu jen při změně.
 */
int rp_ovladac(PLSession *s, uint32_t tlacitka, uint8_t l2, uint8_t r2, int16_t lx, int16_t ly, int16_t rx, int16_t ry)
{
	if(!s)
		return -1;
	ChiakiControllerState st;
	chiaki_controller_state_set_idle(&st);
	st.buttons = tlacitka;
	st.l2_state = l2;
	st.r2_state = r2;
	st.left_x = lx;
	st.left_y = ly;
	st.right_x = rx;
	st.right_y = ry;
	return (int)chiaki_session_set_controller_state(relace(s), &st);
}

#ifdef __APPLE__
#include <AudioToolbox/AudioToolbox.h>
#define RP_MAC_BUF 12
#endif

/** Zvuk z PS5: Opus → PCM 16 bitů → výstup systému (Windows waveOut, Mac AudioQueue). */
typedef struct
{
	OpusDecoder *opus;
	int kanaly;
	int16_t pcm[5760 * 2];
	ChiakiAudioSink sink;
#ifdef _WIN32
	HWAVEOUT wo;
	WAVEHDR hlavicky[12];
	int16_t *data[12];
	size_t velikost;
	int dalsi;
#endif
#ifdef __APPLE__
	AudioQueueRef fronta;
	AudioQueueBufferRef buf[RP_MAC_BUF];
	volatile int volny[RP_MAC_BUF];
	int bezi;
#endif
	volatile int hlasitost;   // 0–100
} RpZvuk;

#ifdef __APPLE__
/** AudioQueue vrátila přehranou vyrovnávací paměť – je zase volná. */
static void mac_vraceno(void *user, AudioQueueRef q, AudioQueueBufferRef b)
{
	(void)q;
	RpZvuk *z = user;
	for(int i = 0; i < RP_MAC_BUF; i++)
		if(z->buf[i] == b)
			z->volny[i] = 1;
}
#endif

static void zvuk_hlavicka(ChiakiAudioHeader *h, void *user)
{
	RpZvuk *z = user;
	if(z->opus)
		return;
	int e = 0;
	z->kanaly = h->channels ? h->channels : 2;
	z->opus = opus_decoder_create((opus_int32)(h->rate ? h->rate : 48000), z->kanaly, &e);
	if(e != OPUS_OK)
	{
		z->opus = NULL;
		return;
	}
#ifdef _WIN32
	WAVEFORMATEX f;
	memset(&f, 0, sizeof(f));
	f.wFormatTag = WAVE_FORMAT_PCM;
	f.nChannels = (WORD)z->kanaly;
	f.nSamplesPerSec = h->rate ? h->rate : 48000;
	f.wBitsPerSample = 16;
	f.nBlockAlign = (WORD)(f.nChannels * 2);
	f.nAvgBytesPerSec = f.nSamplesPerSec * f.nBlockAlign;
	if(waveOutOpen(&z->wo, WAVE_MAPPER, &f, 0, 0, CALLBACK_NULL) != MMSYSERR_NOERROR)
		z->wo = NULL;
	z->velikost = sizeof(z->pcm);
	for(int i = 0; i < 12; i++)
	{
		z->data[i] = calloc(1, z->velikost);
		memset(&z->hlavicky[i], 0, sizeof(WAVEHDR));
		z->hlavicky[i].dwFlags = WHDR_DONE;
	}
#endif
#ifdef __APPLE__
	AudioStreamBasicDescription f;
	memset(&f, 0, sizeof(f));
	f.mSampleRate = h->rate ? h->rate : 48000;
	f.mFormatID = kAudioFormatLinearPCM;
	f.mFormatFlags = kLinearPCMFormatFlagIsSignedInteger | kLinearPCMFormatFlagIsPacked;
	f.mChannelsPerFrame = (UInt32)z->kanaly;
	f.mBitsPerChannel = 16;
	f.mBytesPerFrame = f.mBytesPerPacket = (UInt32)(z->kanaly * 2);
	f.mFramesPerPacket = 1;
	if(AudioQueueNewOutput(&f, mac_vraceno, z, NULL, NULL, 0, &z->fronta) != noErr)
		z->fronta = NULL;
	for(int i = 0; z->fronta && i < RP_MAC_BUF; i++)
		if(AudioQueueAllocateBuffer(z->fronta, sizeof(z->pcm), &z->buf[i]) == noErr)
			z->volny[i] = 1;
#endif
}

static void zvuk_snimek(uint8_t *buf, size_t len, void *user)
{
	RpZvuk *z = user;
	if(!z->opus)
		return;
	int n = opus_decode(z->opus, buf, (opus_int32)len, z->pcm, 5760, 0);
	if(n <= 0)
		return;
	int h = z->hlasitost;
	if(h < 100)
		for(int i = 0; i < n * z->kanaly; i++)
			z->pcm[i] = (int16_t)(z->pcm[i] * h / 100);
#ifdef _WIN32
	if(!z->wo)
		return;
	// volná vyrovnávací paměť; když jsou všechny ve hře (zvuk se zpožďuje), snímek se zahodí – radši výpadek než zpoždění
	for(int k = 0; k < 12; k++)
	{
		int i = (z->dalsi + k) % 12;
		WAVEHDR *w = &z->hlavicky[i];
		if(!(w->dwFlags & WHDR_DONE))
			continue;
		if(w->dwFlags & WHDR_PREPARED)
			waveOutUnprepareHeader(z->wo, w, sizeof(WAVEHDR));
		size_t bajtu = (size_t)n * z->kanaly * 2;
		memcpy(z->data[i], z->pcm, bajtu);
		memset(w, 0, sizeof(WAVEHDR));
		w->lpData = (LPSTR)z->data[i];
		w->dwBufferLength = (DWORD)bajtu;
		waveOutPrepareHeader(z->wo, w, sizeof(WAVEHDR));
		waveOutWrite(z->wo, w, sizeof(WAVEHDR));
		z->dalsi = (i + 1) % 12;
		return;
	}
#endif
#ifdef __APPLE__
	if(!z->fronta)
		return;
	for(int i = 0; i < RP_MAC_BUF; i++)
	{
		if(!z->volny[i] || !z->buf[i])
			continue;
		z->volny[i] = 0;
		UInt32 bajtu = (UInt32)((size_t)n * z->kanaly * 2);
		memcpy(z->buf[i]->mAudioData, z->pcm, bajtu);
		z->buf[i]->mAudioDataByteSize = bajtu;
		AudioQueueEnqueueBuffer(z->fronta, z->buf[i], 0, NULL);
		if(!z->bezi && AudioQueueStart(z->fronta, NULL) == noErr)
			z->bezi = 1;
		return;
	}
	// všechny vyrovnávací paměti ve hře – snímek se zahodí (radši výpadek než zpoždění)
#endif
}

/** Zvuk ke spojení – volat po pl_session_create a před pl_session_start. NULL = bez zvuku. */
RpZvuk *rp_zvuk_pripoj(PLSession *s, int hlasitost)
{
	if(!s)
		return NULL;
	RpZvuk *z = calloc(1, sizeof(RpZvuk));
	if(!z)
		return NULL;
	z->hlasitost = hlasitost < 0 ? 0 : (hlasitost > 100 ? 100 : hlasitost);
	z->sink.user = z;
	z->sink.header_cb = zvuk_hlavicka;
	z->sink.frame_cb = zvuk_snimek;
	chiaki_session_set_audio_sink(relace(s), &z->sink);
	return z;
}

void rp_zvuk_hlasitost(RpZvuk *z, int hlasitost) { if(z) z->hlasitost = hlasitost < 0 ? 0 : (hlasitost > 100 ? 100 : hlasitost); }

/** Uvolnit až po pl_session_join. */
void rp_zvuk_free(RpZvuk *z)
{
	if(!z)
		return;
#ifdef _WIN32
	if(z->wo)
	{
		waveOutReset(z->wo);
		for(int i = 0; i < 12; i++)
			if(z->hlavicky[i].dwFlags & WHDR_PREPARED)
				waveOutUnprepareHeader(z->wo, &z->hlavicky[i], sizeof(WAVEHDR));
		waveOutClose(z->wo);
	}
	for(int i = 0; i < 12; i++)
		free(z->data[i]);
#endif
#ifdef __APPLE__
	if(z->fronta)
	{
		AudioQueueStop(z->fronta, true);
		AudioQueueDispose(z->fronta, true);
	}
#endif
	if(z->opus)
		opus_decoder_destroy(z->opus);
	free(z);
}

// ---------------- ovladač přes SDL2 (DualSense, DualShock 4, Xbox, další) ----------------
//
// SDL2 je v knihovně staticky (pc/chiaki/CMakeLists.txt). Volá se z jednoho vlákna okna aplikace (init i čtení),
// ~250× za sekundu. DualSense / DualShock: tlačítka 1 : 1 (touchpad, Create, PS); ostatní: Back = touchpad, Back + Start = PS.

#include <SDL.h>

static int sdl_stav = 0;            // 0 = nezkoušeno, 1 = běží, -1 = nejde
static SDL_GameController *pad = NULL;
static char pad_jmeno[128];

/** Spustí SDL (jen ovladače). 0 = v pořádku. */
int rp_pad_start(void)
{
	if(sdl_stav)
		return sdl_stav > 0 ? 0 : -1;
	SDL_SetHint(SDL_HINT_JOYSTICK_ALLOW_BACKGROUND_EVENTS, "1");
	SDL_SetHint(SDL_HINT_JOYSTICK_HIDAPI_PS5, "1");
	SDL_SetHint(SDL_HINT_JOYSTICK_HIDAPI_PS4, "1");
	if(SDL_Init(SDL_INIT_GAMECONTROLLER) < 0)
	{
		sdl_stav = -1;
		return -1;
	}
	sdl_stav = 1;
	return 0;
}

/** Jméno připojeného ovladače (pro Domů) – prázdné = žádný. */
const char *rp_pad_jmeno(void) { return pad ? pad_jmeno : ""; }

static int16_t osa(SDL_GameControllerAxis a) { return (int16_t)SDL_GameControllerGetAxis(pad, a); }
static int tl(SDL_GameControllerButton b) { return SDL_GameControllerGetButton(pad, b) ? 1 : 0; }

/**
 * Stav prvního ovladače ve tvaru pro rp_ovladac (tlačítka ChiakiControllerButton, spouště 0–255, páčky s osou Y dolů).
 * Vrací 1 = ovladač je, 0 = žádný, -1 = SDL nejde.
 */
int rp_pad_cti(uint32_t *tlacitka, uint8_t *l2, uint8_t *r2, int16_t *lx, int16_t *ly, int16_t *rx, int16_t *ry)
{
	if(sdl_stav <= 0)
		return -1;
	SDL_GameControllerUpdate();
	if(pad && !SDL_GameControllerGetAttached(pad))
	{
		SDL_GameControllerClose(pad);
		pad = NULL;
	}
	if(!pad)
	{
		SDL_PumpEvents();
		for(int i = 0; i < SDL_NumJoysticks(); i++)
			if(SDL_IsGameController(i) && (pad = SDL_GameControllerOpen(i)))
			{
				const char *n = SDL_GameControllerName(pad);
				snprintf(pad_jmeno, sizeof(pad_jmeno), "%s", n ? n : "ovladač");
				break;
			}
		if(!pad)
			return 0;
	}
	SDL_GameControllerType typ = SDL_GameControllerGetType(pad);
	int ps = typ == SDL_CONTROLLER_TYPE_PS4 || typ == SDL_CONTROLLER_TYPE_PS5;
	uint32_t t = 0;
	t |= tl(SDL_CONTROLLER_BUTTON_A) ? CHIAKI_CONTROLLER_BUTTON_CROSS : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_B) ? CHIAKI_CONTROLLER_BUTTON_MOON : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_X) ? CHIAKI_CONTROLLER_BUTTON_BOX : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_Y) ? CHIAKI_CONTROLLER_BUTTON_PYRAMID : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_DPAD_LEFT) ? CHIAKI_CONTROLLER_BUTTON_DPAD_LEFT : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_DPAD_RIGHT) ? CHIAKI_CONTROLLER_BUTTON_DPAD_RIGHT : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_DPAD_UP) ? CHIAKI_CONTROLLER_BUTTON_DPAD_UP : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_DPAD_DOWN) ? CHIAKI_CONTROLLER_BUTTON_DPAD_DOWN : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_LEFTSHOULDER) ? CHIAKI_CONTROLLER_BUTTON_L1 : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_RIGHTSHOULDER) ? CHIAKI_CONTROLLER_BUTTON_R1 : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_LEFTSTICK) ? CHIAKI_CONTROLLER_BUTTON_L3 : 0;
	t |= tl(SDL_CONTROLLER_BUTTON_RIGHTSTICK) ? CHIAKI_CONTROLLER_BUTTON_R3 : 0;
	int back = tl(SDL_CONTROLLER_BUTTON_BACK), start = tl(SDL_CONTROLLER_BUTTON_START);
	if(ps)
	{
		t |= start ? CHIAKI_CONTROLLER_BUTTON_OPTIONS : 0;
		t |= back ? CHIAKI_CONTROLLER_BUTTON_SHARE : 0;
		t |= tl(SDL_CONTROLLER_BUTTON_TOUCHPAD) ? CHIAKI_CONTROLLER_BUTTON_TOUCHPAD : 0;
		t |= tl(SDL_CONTROLLER_BUTTON_GUIDE) ? CHIAKI_CONTROLLER_BUTTON_PS : 0;
	}
	else if(back && start)
		t |= CHIAKI_CONTROLLER_BUTTON_PS;
	else
	{
		t |= start ? CHIAKI_CONTROLLER_BUTTON_OPTIONS : 0;
		t |= back ? CHIAKI_CONTROLLER_BUTTON_TOUCHPAD : 0;
		t |= tl(SDL_CONTROLLER_BUTTON_GUIDE) ? CHIAKI_CONTROLLER_BUTTON_PS : 0;
	}
	*tlacitka = t;
	*l2 = (uint8_t)(osa(SDL_CONTROLLER_AXIS_TRIGGERLEFT) >> 7);
	*r2 = (uint8_t)(osa(SDL_CONTROLLER_AXIS_TRIGGERRIGHT) >> 7);
	*lx = osa(SDL_CONTROLLER_AXIS_LEFTX);
	*ly = osa(SDL_CONTROLLER_AXIS_LEFTY);
	*rx = osa(SDL_CONTROLLER_AXIS_RIGHTX);
	*ry = osa(SDL_CONTROLLER_AXIS_RIGHTY);
	return 1;
}

// ---------------- vibrace ovladače (hraní na PC) ----------------
//
// Událost RUMBLE z PS5 vrstva plchiaki.c zahazuje (iPhone ani Android ovladač nemají). Tady se před ni vloží vlastní obsluha:
// vibrace pošle do ovladače (SDL), ostatní události předá původní obsluze plchiaki.c beze změny.

typedef struct
{
	ChiakiEventCallback puvodni;
	void *puvodni_user;
} RpVibrace;

static void vibrace_cb(ChiakiEvent *e, void *user)
{
	RpVibrace *v = user;
	if(e->type == CHIAKI_EVENT_RUMBLE)
	{
		if(sdl_stav > 0 && pad)
			SDL_GameControllerRumble(pad, (Uint16)(e->rumble.left * 257), (Uint16)(e->rumble.right * 257), 5000);
		return;
	}
	if(v->puvodni)
		v->puvodni(e, v->puvodni_user);
}

/** Vibrace ke spojení – volat po pl_session_create a před pl_session_start. Uvolnit po pl_session_join. */
RpVibrace *rp_vibrace_pripoj(PLSession *s)
{
	if(!s)
		return NULL;
	RpVibrace *v = calloc(1, sizeof(RpVibrace));
	if(!v)
		return NULL;
	ChiakiSession *cs = relace(s);
	v->puvodni = cs->event_cb;
	v->puvodni_user = cs->event_cb_user;
	chiaki_session_set_event_cb(cs, vibrace_cb, v);
	return v;
}

void rp_vibrace_free(RpVibrace *v)
{
	if(sdl_stav > 0 && pad)
		SDL_GameControllerRumble(pad, 0, 0, 0);
	free(v);
}
