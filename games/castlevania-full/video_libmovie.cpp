// The full game plays its clips through the same libmovie answer as the demo: same Unity (2022.3.62f2), same libmovie
// (NintendoSDK_movie-19_3_16), the same 25 imports, and Unity's media code is the demo's 0x3340 further (Extractor at
// main+0x1271828, Decoders at main+0x12701b0 (video, format 4) and main+0x1270db4 (audio, format 1), the same vtable
// offsets). Nothing in it depends on a main address. docs/castlevania/studies/video-1510.md.
#include "../castlevania/video_libmovie.cpp"
