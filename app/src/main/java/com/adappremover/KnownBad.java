package com.adappremover;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Set;

/**
 * Exact app IDs of the "Vapor" ad-fraud apps reported by Bitdefender Labs in March 2025, stored
 * as the first 16 hex digits of each ID's SHA-256.
 * Source: https://github.com/bitdefender/malware-ioc (vapor_malware/packages.csv)
 */
final class KnownBad {
    private static final int LEN = 16;
    private static final String HASHES = "00709d690fae890100c5cb655d5323da0183f375d993e8980274e9ee31eeb4c902dc4d1662415e07"
            + "03c7d06250397da305d860c9e516d63c05e286f6defc5b7e061d13a21281a1160650ac4050970878"
            + "06b20877e1ab5436081b920f24d2830e091961bf77b315a509ad25567ddb8a850a01dc034e653c6e"
            + "0abfbc46c562c8e90db6a25f364de3b30f570ec210f69ad81050d2c153872fd610d7c93fe4affc75"
            + "1115cf5e23e3976d117be8d8f28c29bd118fe532dda90c2111b09d6897680dc413e0412ccc623815"
            + "13ecdbfdf092631f13f72a0924285b9e154c3685ac568a271595d2d166edd86c16adb50430be82de"
            + "17454b007e72ec8b177b194bb841c0ad17ff94caa6f7db0a19abd8db86d4461819f591db40321e13"
            + "1c42160f33ee024f1cdebfd9757aaa8b1d67d070053524e61dd7ae2445c62a291e308ebe425e374d"
            + "1ebf3f96bfb60ce31f608617100adb841f92b099c5ad9eb51fcf948c33f2fece203390740ad50d3e"
            + "20dc901f14ac5961214e02da4766facf21b530269e744c3c2232d347b5d874c5224cf40ba402ee47"
            + "225360d411f4a782229abf28e1bf8ab2229b56b60627e50f23cb31692ca2700e2666ae7a2ce9c0e8"
            + "26ce448e3d0969982856713bff56a39c29f31ef7d309ad152ad04cb45acd2bf22af29ed0182e4fdc"
            + "2b6985052fd54a5a2bab79844011414b2bbd68c250794ab62c01632ec011d4fc2c08fbac88151289"
            + "2d0e83256cf42a7b2e289fec23bd09892fb2fcaf68ee00133054c9e9f54b6c3f3081c3252945088b"
            + "31009b1aa923363a31ed31e850c4a1e13201876a1841660433b0fe3488de06f833c4941150e75890"
            + "348d2cde5f1525b435ddb304673e09d536049216c27a43d6367354253120430437e72a8ed458bad1"
            + "383ade460bdb8f05384f82581f104be638806f4dda182e89389ad981babcbdc639f1a3ecedc88d3d"
            + "3a62b222a6c543f53bf60db7078f62b53c336b5f27bcf6073dccc6884d19940e3f1c816f5f272553"
            + "41ff89ad582d82f14206907dca15838b431a5ef113888d7046a9d8897e4ae99f46db75e7ef3beb19"
            + "486ed1b28db5ff00499b1ad76f81ac4949c60e9e1599adf04ae5fb30b322f0014b4712208d222451"
            + "4c2d578a0ace61184c923a3f7b73eb854d1d4ce28759cf204d6923a66b8ec82c4dd8166dface285f"
            + "4e067c879d10e9f24e1b919ba170f05250b2b729d189c37851e912f33899f2e25228557e18fe3110"
            + "524b0f4819849258540ab0588b2f2eb654dbf61bd050cbed55aefb9efe05e861565062387096c369"
            + "56f486ea4801340c5a6e5eae5cb55ca85b22d0aebcbe0c4b5b491edb2a513f435ca29b97851046ca"
            + "5d0a2818c21881945e19df7a3ce393c75e27344b756edba25e4952ea2ac28e9f5e61ba1d434051b6"
            + "5ed6e5fa1a81930860171a261471769860a1d5114b41cf3161f2e4034ad93cac63ab84a343a30c8e"
            + "64c3bf0d700bb4d56513bbe38d9cf6a4668fff227ef3ffe86773265f7b5f047167fc966d880f00b8"
            + "6812666d54df03c768f0e0a3df69a72b6abfedc4fab0f7d56b265d31df2af5f36b3d2a1e05c46b26"
            + "6bbae0ec556a97796cd5ae5cbcfec2636f34164e053f85456fba7a0dbaeb7643704b9c1a16747339"
            + "70ead827461a1ff171d4e024afe48e3273094f892ab702c9750f17d33e9642637591d8b9bb8f8f05"
            + "7627f84ad600f589763f07181268671c766d897b14648a0076b6d8da3011fc9c76b9cc5a076cd8f8"
            + "7796e6d66d6f55ec77a962666374e47c782001d1b6f5169a78ac5c46f0d53a7d794ce5138c4b3c3f"
            + "7b21ff1fa69717fa7b4b55a90e58921b7b5a5716dc3d5eb47d6b0838c61e02587d9fd1d57a7c5c5d"
            + "7de311dcc3e08a427e1f42d7b23529177fc3751a860bdc4b8158ad446bdc6095819e853c7ac09ac9"
            + "82c35eea610118b283bc9ff4d20956e78613258f2753ebb3876dc20a194805bb879f461b9d321a0c"
            + "88762eae0671898d890b9cec93ac55fb8913d30aeb29290c89333d18a843876d8d0a969e339e003c"
            + "8d413f51a5d054d58e3570afb9c43fc98e389741941b49a48ea26907252bb0028f8aff5c9d217a69"
            + "90634b85dad3f67b9081a2590b0cbddf91160495990ce88b930ac95185f1af4293d0467a8e109855"
            + "948383860fd9e4b1955038d7a334faa2956cced42be81aa8968581921a207b5c9782b16692bab3b0"
            + "98ab0ab57d44d54d98d0e5997d2beb9f9921d26c9ff2718399733f1b21fbe72d9cebde0f29d06814"
            + "9e29c17b3350a0789f227986ab1287199f271c8b5091a2b7a108a5543de51496a11a907c1a662b94"
            + "a13ef91b9af79d47a222d2d32bb5b0d8a2eddd242a8119eba30350368e433b16a38ae3b5a1e2b456"
            + "a3f2843652f8ea42a422c315efa51864a452ebabeedc3cf6a473ffb039005262a654ce7e40cad073"
            + "a886226a3d5ba19ea93a337cb8cdfabcabcf86113bc5ea68aceadaed6db4a6f9ad7b13598c0bb18b"
            + "ad857bd46f587d21ad9f5bd22e42ca98adfb2b94f2cfeb28ae0f26d384020102af83c3b9bf636d56"
            + "b018edbf46ae01ceb28e85bc775b1138b294b7e8996c49e0b488dbe27b671492b4b0a97133dce0f5"
            + "b5781a6acf927f70b5e6bfd44da7e61eb6dda341355e997eb8b9318b05f352fbb8c622b5c62f2817"
            + "b9a611502ee3df9dbb7cf6041ed1b99bbccfe3ded7efa1c6be22bd7f2b7b2f87bee300bf4f0f6db9"
            + "bee69bd0e5a3d954bf10243e1903321cbfe5d0c1add61f8ac067a89c9e92fcaac0b33b0f95ff2f7f"
            + "c2d3414f22081a66c31ff9c95ba0cd66c4c1e2432636f924c684eaed75a29169c733a5f718242ed5"
            + "c73c959d71a68146c836fc6f0f59de04c8b4aef26ac4c42ac8ee555cc01028f8ca8310efd4191fb7"
            + "caafe786cb79a450cae2de392ee3ca57cb46d36eaea830e9cbbca6ce7096379ccbbf29ae8df4baf6"
            + "cc587a041c1dea0acde48508c52644b7ce17bf0696dc346dcf037a84f302a41fd00863d45b2954db"
            + "d02e83ab34a2da82d094ca125490acc5d0de4f04a7d979a1d2502b6a3e9d5078d2ee2f9d3c81e330"
            + "d3841169e88c2c97d42c3b2aa9c2689cd4ff803f0d582a07d59d92adf8c7078ed63042ec7b22189c"
            + "d630a0d84ce504b5db60ca6c6e9c2457dc7be9e6e84bfc3bdca9da0c9724b301dd20dffdf634d8ea"
            + "dda464dc9f5880a6ddf54312c32ef2a2de2b59e916b16838de69f0c374573378de7b9267cd8bc4cb"
            + "df782698190aa367e09970772a59bb1ce111b139acb7ec9ae193e1561004a449e2f8538d29e63543"
            + "e402eb97fe4db5c1e4ea8971cbf57df3e6245eb73c232687e8fcd9da0a559b35e95b4f22343b5b96"
            + "e9bfb889f6161da5eab33872c3e0683aeb98ce25e257487bed3c91f9d3ae1440edb7397fe2081d1f"
            + "f003258073913153f01687f64be00e22f0a3d0418cfbdadef2eff6c62f7e3fa8f34df6bbff42d847"
            + "f39f38be8308c261f5661d34381177b9f567cad7f5e705fcf5f9d15020cef070f69e4659fef5eb91"
            + "f8f6d1b1a65b41dbf9781ac5dccc293bf9ad4e333eb91313f9c311dd6bc6df68f9cc9e09b7834984"
            + "f9fb0e7146d6f97cfa14a47c04691efefb1279a8ccc4df32fb1acbed63f699cffb1dcfed9303297b"
            + "fbc1de56415a8d0bfbcb2ebdf34ec8b5fc019160e2257dc2fc3df4ac2bd3010cfcc041297d45d108"
            + "fcd0f2c3c50c6556fcfe1dcec71d0649fd49d06f42ac6d03fe24acba88365e57fe2a98b42c28f573"
            + "fe775b5b43a900d3";
    private static final Set<String> SET = new HashSet<>();
    static {
        for (int i = 0; i < HASHES.length(); i += LEN) SET.add(HASHES.substring(i, i + LEN));
    }

    static int size() { return SET.size(); }

    static boolean contains(String pkg) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(pkg.getBytes(StandardCharsets.UTF_8));
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < LEN / 2; i++) s.append(String.format("%02x", d[i] & 0xff));
            return SET.contains(s.toString());
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e); // every Android version has SHA-256
        }
    }

    private KnownBad() {}
}
