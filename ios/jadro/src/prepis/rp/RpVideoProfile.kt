// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Kodek obrazu (díl 2, § 1): RP-StreamingType a jméno do launch spec. */
enum class RpCodec(val streamingType: Int, val launchName: String, val hdr: Boolean) {
    H264(1, "avc", false), H265(2, "hevc", false), H265_HDR(3, "hevc", true)
}

enum class RpResolution(val width: Int, val height: Int, val bitrateKbps: Int) {
    P360(640, 360, 2000), P540(960, 540, 6000), P720(1280, 720, 10000), P1080(1920, 1080, 15000)
}

data class RpVideoProfile(val width: Int, val height: Int, val maxFps: Int, val bitrateKbps: Int, val codec: RpCodec) {
    companion object {
        fun preset(res: RpResolution, fps: Int = 30, codec: RpCodec = RpCodec.H264): RpVideoProfile =
            RpVideoProfile(res.width, res.height, fps, res.bitrateKbps, codec)
    }
}
