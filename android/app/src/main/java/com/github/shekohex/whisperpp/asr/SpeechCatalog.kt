package com.github.shekohex.whisperpp.asr

// Generated from TelegramMessenger/TinyASR at REVISION: every file was downloaded, checked against the repository's
// hashes, unpacked, and every pack loaded with the engine to check its language codes. To move to a newer revision,
// change REVISION and every size and hash here together; phones then offer the new files and keep the old ones working.

/** One file of the repository: what is downloaded (gzipped) and what it unpacks to. */
internal data class SpeechFile(val name: String, val size: Long, val sha256: String, val diskSize: Long, val diskSha256: String)

/** One model file and the languages it is offered for. */
internal data class SpeechPack(val id: String, val file: SpeechFile, val languages: List<String>)

/**
 * A language as the settings list it. [code] is what the recognizer takes, [lid] what language detection calls it,
 * [tag] names it on screen, [pack] is the file downloaded for it.
 */
internal data class SpeechLanguage(val key: String, val code: String, val lid: String, val tag: String, val pack: String)

internal object SpeechCatalog {
    const val REVISION = "7a22af6ecb5b28aab96afb92be6b528b079a4d7d"
    const val BASE_URL = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/$REVISION/models/"

    // Shared by every pack: speech detection, language detection, paragraphs.
    val VAD = SpeechFile("silero_vad.onnx", 1_936_861, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13", 2_204_103, "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31")
    val LID = SpeechFile("tinylid.bin", 3_877_996, "40237963d6012b31ac8a62a3efe887f0a1a1a07ed6dd99bf0b3e48b739029876", 4_443_098, "fd4535843d26625a3267b5ca269e145007c62188da718672930bb409653e64bc")
    val PARAGRAPHS = SpeechFile("tinypar.tpar", 714_826, "cc84c450dd4e4fd84932e09f1e4154cced22ce2026a2e949d26ceeca072a4d50", 809_036, "0a1d94dd4580a67ba3a38946ff66681e2640bf02e411604410a12b6103896ac9")
    val SHARED = listOf(VAD, LID, PARAGRAPHS)

    val PACKS = listOf(
        SpeechPack("am", SpeechFile("am.tzf", 36_730_123, "51a75b6df8bdc1b1d220015c5a9849499dfe63b8e1c59b7e9d4fa5777f6bb827", 41_182_851, "a055c0c0e7b50a5ee20f1a7185f8da096138e3f6f863abac93cb2eae8f4b59e6"), listOf("am")),
        SpeechPack("ar", SpeechFile("ar.tzf", 31_288_180, "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3", 47_732_701, "9d7104277ee5cb5e6e2b66ad135ea1eea841ea43b1eb4108227e1ad47bcfaf41"), listOf("ar")),
        SpeechPack("be", SpeechFile("be.tzf", 36_771_925, "550c75a2e67f7d9a8f9a294a30d174ea3d4e6823035ce7905581f034c406f744", 41_182_431, "9a7deed4e0a6d5e9a6c700b4f50a450fccd0866c13aebea8cd6600aca3491e40"), listOf("be")),
        SpeechPack("bg-sr-hr-bs-sl-mk", SpeechFile("bg-sr-hr-bs-sl-mk.tzf", 36_792_910, "5a0818f88129b4ca15a6e5684901329a056661d9b8b8025d69ac8bb242d9d189", 41_178_617, "e368b3d48c6cf6d33f7b601eda3eed32c29240ac84ee03950daedcc41e4f9eb3"), listOf("bg", "sr", "hr", "bs", "sl", "mk")),
        SpeechPack("bn", SpeechFile("bn.tzf", 35_834_382, "acf676cdf33b97072f83224a5af7af105f1a4d86d7e448b6a4afc5d387cba791", 40_115_488, "4ffebaba81f6b29ea4a17e36c7027469b582ef53bd813c640176db3418bb8d04"), listOf("bn")),
        SpeechPack("el", SpeechFile("el.tzf", 35_845_004, "d3f8672c1908d2bcc34c92ee33b32ea89deea0c0e94559b923d5b4a7f3cc2361", 40_113_843, "1812d4438bf59356ffc03658f2a6889b59a7dec00269f3735a0c7465e55c5c6a"), listOf("el")),
        SpeechPack("en-es-it-pt", SpeechFile("en-es-it-pt.tzf", 32_201_841, "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20", 36_923_569, "93d31b5893148bc52012611ad0075fd84d1b51eee5b32bac8fca39fa1c8afdf3"), listOf("en", "es", "it", "pt")),
        SpeechPack("en-fa", SpeechFile("en-fa.tzf", 30_111_631, "026ec5da9f9eede7619f2c18e1fe2766a389dd6368f998572d2edc7cb9e36411", 34_619_127, "35464d05b0f542c898a1194fb7d5abcb99f2743760abcf4dc48934e08a0583c8"), listOf("en", "fa")),
        SpeechPack("en-km", SpeechFile("en-km.tzf", 30_127_841, "3c967ecf85208ef859f8610084df306b844f01a82f072aeda1413f960774d590", 34_618_350, "5ab914b9d8e694ebfbb97483e732b0988ba2921baf4d36ce65f75182ca8d92d1"), listOf("en", "km")),
        SpeechPack("en-ru-uk", SpeechFile("en-ru-uk.tzf", 33_400_935, "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53", 38_257_705, "78ab8bfdf294829dcc804ec9403283bb9ce4e69483ea59812c49ea5934b7ee69"), listOf("en", "ru", "uk")),
        SpeechPack("fr-de", SpeechFile("fr-de.tzf", 32_274_593, "bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226", 37_013_290, "18d414e8063fc51930fde88790432d1072043f8a23962c494371471d3cdbb4dc"), listOf("fr", "de")),
        SpeechPack("gu-bn-pa-si-or-as", SpeechFile("gu-bn-pa-si-or-as.tzf", 38_290_793, "5199fb8981ed019731d7baa1b078043607814b9c10ee76f0ef741a4583d9c83d", 42_788_832, "51e11a0bd0b8f4d5ca1f5fd30211fb9f5f06e9de6a19a7a14af079e7c96bbab1"), listOf("gu", "bn", "pa", "si", "or", "as")),
        SpeechPack("he", SpeechFile("he.tzf", 37_799_563, "dcda824d137c690816796803af6dfccaab82beb3a1d9387e446803b12aa2d365", 42_249_722, "5e31c234cc34fa53237b0064ddf077f2d82379948b7897390817b63c9e6e02bf"), listOf("he")),
        SpeechPack("hi-mr-ur", SpeechFile("hi-mr-ur.tzf", 31_845_582, "e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed", 42_916_681, "8b936c34c4aa1857425c016e5e304db87419129d3509835fd539ade5ddd4a133"), listOf("hi", "mr", "ur")),
        SpeechPack("hu-fi-et", SpeechFile("hu-fi-et.tzf", 37_774_766, "1a9748a89206e1dd0d34111d36e9c26e6ce81118da9258287601adcaaebca353", 42_240_304, "0195c174615b8ebf537631b4d7e701afccb4267fbca371d0db6b58ab89790566"), listOf("hu", "fi", "et")),
        SpeechPack("id-ms", SpeechFile("id-ms.tzf", 31_307_736, "5f4dc3a9a59b4ffbac3dfcef3cbd487c1859cb3967f38c1400e7a85230ae7eac", 37_020_915, "6cf71c6dff66da4e56b82cba4aa1b2042674cd3da3ba599e84e9fdf9b3533b3b"), listOf("id", "ms")),
        SpeechPack("ja", SpeechFile("ja.tzf", 38_764_152, "a45ae9ceefd835f445129186d305162ee40a2c7603b2c8bd762e4a51cbb303d7", 43_302_166, "a26b9d0a81371d26fd8bb53feff6488051496d9843da86a74f5838dc560b6da8"), listOf("ja")),
        SpeechPack("ka-hy", SpeechFile("ka-hy.tzf", 36_813_389, "28977ea8f4dae34968e1bc8f717dc8c34773fdbad97e5991c4fa369e22e5d73b", 41_183_471, "597b4283e5d0656afa6442e6e01d080370b4706e089fc518c429cc75a971d2df"), listOf("ka", "hy")),
        SpeechPack("kk-ky", SpeechFile("kk-ky.tzf", 37_766_858, "9af0bc3bb49824d7c5e02a9f81118b19d5d8984af75479a8ab18e8e0ccc7bd12", 42_249_763, "10a4794ec58ad81a25be9e41e15c06f7a0e8fb567091730cdf69309a50a094fd"), listOf("kk", "ky")),
        SpeechPack("ko", SpeechFile("ko.tzf", 37_771_646, "90628502ceb88b0d06f7d47a0d01f2a2c5be7ff5df940050c8a58837396a24f0", 42_241_406, "e35c44fd5da9f41daed7a7a2f18ef5cf3c00946a828de698258a28dce367dc4b"), listOf("ko")),
        SpeechPack("ku", SpeechFile("ku.tzf", 36_787_158, "142e1985f19571e75761fecd7d40d27d67f6c21090e4245cdebbb28205b08ae8", 41_178_347, "0c0a05fb7876b20ebe3abbe58ccddf56f2294561bd75ee175e4a8939f26d20ca"), listOf("ku-Kurmanji", "ku-Sorani")),
        SpeechPack("lt-lv", SpeechFile("lt-lv.tzf", 36_807_639, "908d833e27a77289c20ff114b9567e45836d33eb7b79af037df649906b7d6991", 41_175_992, "6b9cd898258b9e7eef85879e0b41a2af56e91ca6975aa5a570ef3e5f3b388148"), listOf("lt", "lv")),
        SpeechPack("mn", SpeechFile("mn.tzf", 36_715_471, "4ad0c074a4996f2e7de27a96504b5967fb53dc218b1c701c7c7b34d87f50f295", 41_184_009, "499b413f1e53cedb90c535c62ed024622130e67bfe0762fcf4b8a075b583d32d"), listOf("mn")),
        SpeechPack("my", SpeechFile("my.tzf", 35_838_550, "d0deec7b8c745e5f66424c3b98e745d300b0c5f881372a040216dfcbdffda7ce", 40_117_529, "98a6517d220300f8fe9ff2a40b54097a0157149f2efbdf3bc453377b4c65ea09"), listOf("my")),
        SpeechPack("nl-sv-no-da-is-af", SpeechFile("nl-sv-no-da-is-af.tzf", 38_278_216, "f3953e13b986071c11fc333ae6d9ca973fc0a67e9364fb5203e4ac7082e8d234", 42_774_575, "e1e95c3cee91f2c3f812ef772588260b91312858924b791976af831baa1604be"), listOf("nl", "sv", "no", "da", "is", "af")),
        SpeechPack("pl-cs-sk", SpeechFile("pl-cs-sk.tzf", 31_813_763, "66ecf9a7b787e9dc77e8b1eb56357e38f309101ea8c531825b34961f8da891fd", 39_697_123, "85fe86f3c4dd21c290d8e564def1b3c0b45c92590a39f17baf3205d16189ca84"), listOf("pl", "cs", "sk")),
        SpeechPack("ro-sq", SpeechFile("ro-sq.tzf", 36_809_390, "3ded1e7a2330cf38ebabbf1521d90f91ab6f3c32fbf01be009910fc190546d91", 41_175_750, "4e87e1938a0ec5c6e709c9e8188cb206e70c85abaa02097ce4ea2d7e6da335bf"), listOf("ro", "sq")),
        SpeechPack("ta-te-kn-ml", SpeechFile("ta-te-kn-ml.tzf", 38_749_394, "650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853", 43_324_246, "f00f25e36f8c93b2fa5dc013551082da6084efc23154eab9f60aaf35500659e4"), listOf("ta", "te", "kn", "ml")),
        SpeechPack("tg", SpeechFile("tg.tzf", 36_742_394, "362f72d70df36b7c7dfeb78b440165d2c3035468dcb39eed0997aa371ebe2f69", 41_182_427, "1b08f1e609a6d5f92e7f1e38ef9177318736edba49846278df07078a0ae0fd21"), listOf("tg")),
        SpeechPack("th-lo", SpeechFile("th-lo.tzf", 36_804_870, "0293cfe94a3a344c308365e348570427d6436f7bcc737da961d69eedc4c2b7d8", 41_183_271, "2d80ed75a6ac3e7e7bf7a584f8ec3c879e82f100e5d0a5559147623e1764a42e"), listOf("th", "lo")),
        SpeechPack("tk", SpeechFile("tk.tzf", 36_778_359, "17c8a03f92f6a80f3d20536fea81b685b8fe801f7b2226c767cf0f27fb27c967", 41_178_490, "949368e54cf9627e7efb169359b4efbc371a05f72db30a0065d5cb939d579fac"), listOf("tk")),
        SpeechPack("tr-az", SpeechFile("tr-az.tzf", 31_313_496, "8c24de3262e4615cb0734a32be7ebf9e48eaddf60d9a9bfd4f95d16bb0691a78", 37_020_527, "7026d94521e77c9a85daa14a24a5b255cb27fce9455de2bb4d1c92a3ff2cd3e6"), listOf("tr", "az")),
        SpeechPack("tt-ba", SpeechFile("tt-ba.tzf", 37_754_681, "3417ec872ce7cd9fff0935534a01d788d05b66d5c3e1b6c84f2b46d020442052", 42_248_672, "ec7282b816c9a8f2086b3ca97ee88a585f14b576c27fed3679b79039700b326c"), listOf("tt", "ba")),
        SpeechPack("uz", SpeechFile("uz.tzf", 34_192_838, "28593eb4d94907077162a508c3953913e25ee1ae7e1c49888812e86e4a955546", 39_151_265, "1d792a998e99f902e9fb5222efcbf9c0672bcd933f7b547f796dc5e29586058a"), listOf("en", "uz-Latn", "uz-Cyrl")),
        SpeechPack("vi", SpeechFile("vi.tzf", 36_794_068, "57435cb0ccc03aabd571b15fe550dcb5474f7abc75d4e7f541aaa7d5cf6d25fe", 41_179_177, "6c4f2ad58ad6444bae8c636c98d0ed6ef8305f266bac5769d948dcb366ade31f"), listOf("vi")),
        SpeechPack("yue", SpeechFile("yue.tzf", 39_728_127, "8e7cce5aed5c546930259bb7f0eb5073b72194c2a403775b5b30e00c32fec29e", 44_359_429, "a1976fee77ded43003a17bfd6c77645b264c79b3d09543e2bb07d26fa648132c"), listOf("yue")),
        SpeechPack("zh", SpeechFile("zh.tzf", 37_248_428, "533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59", 49_852_403, "77e634e6b16298862169df056b9f279dc9d4fd13f982eccc4f690c86a35e1bdd"), listOf("zh-Hans", "zh-Hant")),
    )

    val LANGUAGES = listOf(
        SpeechLanguage("am", "am", "am", "am", "am"),
        SpeechLanguage("ar", "ar-EG", "ar", "ar", "ar"),
        SpeechLanguage("be", "be", "be", "be", "be"),
        SpeechLanguage("bg", "bg", "bg", "bg", "bg-sr-hr-bs-sl-mk"),
        SpeechLanguage("sr", "sr", "sr", "sr", "bg-sr-hr-bs-sl-mk"),
        SpeechLanguage("hr", "hr", "hr", "hr", "bg-sr-hr-bs-sl-mk"),
        SpeechLanguage("bs", "bs", "bs", "bs", "bg-sr-hr-bs-sl-mk"),
        SpeechLanguage("sl", "sl", "sl", "sl", "bg-sr-hr-bs-sl-mk"),
        SpeechLanguage("mk", "mk", "mk", "mk", "bg-sr-hr-bs-sl-mk"),
        SpeechLanguage("bn", "bn", "bn", "bn", "bn"),
        SpeechLanguage("el", "el", "el", "el", "el"),
        SpeechLanguage("en", "en", "en", "en", "en-ru-uk"),
        SpeechLanguage("es", "es", "es", "es", "en-es-it-pt"),
        SpeechLanguage("it", "it", "it", "it", "en-es-it-pt"),
        SpeechLanguage("pt", "pt", "pt", "pt", "en-es-it-pt"),
        SpeechLanguage("fa", "fa", "fa", "fa", "en-fa"),
        SpeechLanguage("km", "km", "km", "km", "en-km"),
        SpeechLanguage("ru", "ru", "ru", "ru", "en-ru-uk"),
        SpeechLanguage("uk", "uk", "uk", "uk", "en-ru-uk"),
        SpeechLanguage("fr", "fr", "fr", "fr", "fr-de"),
        SpeechLanguage("de", "de", "de", "de", "fr-de"),
        SpeechLanguage("gu", "gu", "gu", "gu", "gu-bn-pa-si-or-as"),
        SpeechLanguage("pa", "pa", "pa", "pa", "gu-bn-pa-si-or-as"),
        SpeechLanguage("si", "si", "si", "si", "gu-bn-pa-si-or-as"),
        SpeechLanguage("or", "or", "or", "or", "gu-bn-pa-si-or-as"),
        SpeechLanguage("as", "as", "as", "as", "gu-bn-pa-si-or-as"),
        SpeechLanguage("he", "he", "he", "he", "he"),
        SpeechLanguage("hi", "hi", "hi", "hi", "hi-mr-ur"),
        SpeechLanguage("mr", "mr", "mr", "mr", "hi-mr-ur"),
        SpeechLanguage("ur", "ur", "ur", "ur", "hi-mr-ur"),
        SpeechLanguage("hu", "hu", "hu", "hu", "hu-fi-et"),
        SpeechLanguage("fi", "fi", "fi", "fi", "hu-fi-et"),
        SpeechLanguage("et", "et", "et", "et", "hu-fi-et"),
        SpeechLanguage("id", "id", "id", "id", "id-ms"),
        SpeechLanguage("ms", "ms", "ms", "ms", "id-ms"),
        SpeechLanguage("ja", "ja", "ja", "ja", "ja"),
        SpeechLanguage("ka", "ka", "ka", "ka", "ka-hy"),
        SpeechLanguage("hy", "hy", "hy", "hy", "ka-hy"),
        SpeechLanguage("kk", "kk", "kk", "kk", "kk-ky"),
        SpeechLanguage("ky", "ky", "ky", "ky", "kk-ky"),
        SpeechLanguage("ko", "ko", "ko", "ko", "ko"),
        SpeechLanguage("ku-Kurmanji", "ku-Kurmanji", "kmr", "kmr", "ku"),
        SpeechLanguage("ku-Sorani", "ku-Sorani", "ckb", "ckb", "ku"),
        SpeechLanguage("lt", "lt", "lt", "lt", "lt-lv"),
        SpeechLanguage("lv", "lv", "lv", "lv", "lt-lv"),
        SpeechLanguage("mn", "mn", "mn", "mn", "mn"),
        SpeechLanguage("my", "my", "my", "my", "my"),
        SpeechLanguage("nl", "nl", "nl", "nl", "nl-sv-no-da-is-af"),
        SpeechLanguage("sv", "sv", "sv", "sv", "nl-sv-no-da-is-af"),
        SpeechLanguage("no", "no-Bokmål", "no", "no", "nl-sv-no-da-is-af"),
        SpeechLanguage("da", "da", "da", "da", "nl-sv-no-da-is-af"),
        SpeechLanguage("is", "is", "is", "is", "nl-sv-no-da-is-af"),
        SpeechLanguage("af", "af", "af", "af", "nl-sv-no-da-is-af"),
        SpeechLanguage("pl", "pl", "pl", "pl", "pl-cs-sk"),
        SpeechLanguage("cs", "cs", "cs", "cs", "pl-cs-sk"),
        SpeechLanguage("sk", "sk", "sk", "sk", "pl-cs-sk"),
        SpeechLanguage("ro", "ro", "ro", "ro", "ro-sq"),
        SpeechLanguage("sq", "sq", "sq", "sq", "ro-sq"),
        SpeechLanguage("ta", "ta", "ta", "ta", "ta-te-kn-ml"),
        SpeechLanguage("te", "te", "te", "te", "ta-te-kn-ml"),
        SpeechLanguage("kn", "kn", "kn", "kn", "ta-te-kn-ml"),
        SpeechLanguage("ml", "ml", "ml", "ml", "ta-te-kn-ml"),
        SpeechLanguage("tg", "tg", "tg", "tg", "tg"),
        SpeechLanguage("th", "th", "th", "th", "th-lo"),
        SpeechLanguage("lo", "lo", "lo", "lo", "th-lo"),
        SpeechLanguage("tk", "tk", "tk", "tk", "tk"),
        SpeechLanguage("tr", "tr", "tr", "tr", "tr-az"),
        SpeechLanguage("az", "az", "az", "az", "tr-az"),
        SpeechLanguage("tt", "tt", "tt", "tt", "tt-ba"),
        SpeechLanguage("ba", "ba", "ba", "ba", "tt-ba"),
        SpeechLanguage("uz-Latn", "uz-Latn", "uz", "uz-Latn", "uz"),
        SpeechLanguage("uz-Cyrl", "uz-Cyrl", "uz", "uz-Cyrl", "uz"),
        SpeechLanguage("vi", "vi", "vi", "vi", "vi"),
        SpeechLanguage("yue", "yue", "yue", "yue", "yue"),
        SpeechLanguage("zh-Hans", "zh-Hans", "zh", "zh-Hans", "zh"),
        SpeechLanguage("zh-Hant", "zh-Hant", "zh", "zh-Hant", "zh"),
    )

    fun pack(id: String): SpeechPack = PACKS.first { it.id == id }
    fun language(key: String): SpeechLanguage? = LANGUAGES.firstOrNull { it.key == key }
}
