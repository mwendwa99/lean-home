package io.github.mwendwa99.leanhome;

final class ArtKeyTest {
    // Made up at run time, so no scanner takes it for a real key.
    private static final String HEX = String.join("", java.util.Collections.nCopies(16, "0a"));

    static void testValidKeys() {
        T.yes(ArtKey.validKey(HEX), "32 hex characters");
        T.yes(ArtKey.validKey("eyJ" + "a.b-c.d_e"), "read access token");
        T.yes(!ArtKey.validKey(""), "empty");
        T.yes(!ArtKey.validKey(HEX + "0"), "too long");
        T.yes(!ArtKey.validKey(HEX.substring(1) + "&"), "other characters");
    }

    static void testCleansWhatWasTyped() {
        T.eq(HEX, ArtKey.cleanKey(" " + HEX.toUpperCase(java.util.Locale.ROOT) + "\n"));
        T.eq("eyJ" + "A.B.C", ArtKey.cleanKey("eyJ" + "A.B.C "));
        T.eq("GB", ArtKey.cleanRegion(" gb "));
    }

    static void testSavedWinsOverBuiltIn() {
        ArtKey a = ArtKey.read(new ArtKey(HEX, "GB").format(), "built", "US");
        T.eq(HEX, a.key);
        T.eq("GB", a.region);
    }

    static void testBrokenOrMissingFallsBack() {
        for (String saved : new String[] {null, "", "nonsense", "x\nyyy\n", "\r\n"}) {
            ArtKey a = ArtKey.read(saved, "built", "US");
            T.eq("built", a.key);
            T.eq("US", a.region);
        }
    }

    static void testCountryAlone() {
        ArtKey a = ArtKey.read(new ArtKey("", "KE").format(), "built", "US");
        T.eq("built", a.key);
        T.eq("KE", a.region);
    }
}
