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
#include <string.h>
#include <time.h>
#ifdef _WIN32
#include <windows.h>
#endif

/** Verze vrstvy pro PC – okno aplikace ji zapíše do Záznamu (ověření, že se načetla správná knihovna). */
int rp_pc_version(void) { return 2; }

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
