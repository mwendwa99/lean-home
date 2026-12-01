package io.github.mwendwa99.leanhome;

import java.util.Arrays;

final class ApkFilesTest {
    static void testParseKeepsApkPathsOnce() {
        T.eq(Arrays.asList("/sdcard/Download/a b.apk", "/storage/1234-ABCD/c.APK"),
                ApkFiles.parse("/sdcard/Download/a b.apk\r\n/storage/1234-ABCD/c.APK\n/sdcard/Download/a b.apk\n\n"));
    }

    static void testUnsafePathsAreDropped() {
        T.yes(!ApkFiles.safe("/sdcard/Download/x'; reboot; '.apk"), "a quote");
        T.yes(!ApkFiles.safe("/sdcard/Download/$(reboot).apk"), "a command");
        T.yes(!ApkFiles.safe("/sdcard/../data/x.apk"), "..");
        T.yes(!ApkFiles.safe("/data/local/tmp/x.apk"), "outside storage");
        T.yes(!ApkFiles.safe("/sdcard/Download/notes.txt"), "not an APK");
        T.yes(ApkFiles.safe("/sdcard/Download/HD_STREAMZ_Latest_3.9.7 (1).apk"), "a normal download");
    }

    static void testCopyCommandQuotesThePath() {
        T.eq("cat '/sdcard/Download/a b.apk'", ApkFiles.copyCommand("/sdcard/Download/a b.apk"));
        T.eq(null, ApkFiles.copyCommand("/sdcard/Download/a'b.apk"));
    }

    static void testInstallPermissionIsOnlyLeanHomes() {
        T.eq("appops set io.github.mwendwa99.leanhome REQUEST_INSTALL_PACKAGES allow", ApkFiles.ALLOW_INSTALL);
        T.eq("appops set io.github.mwendwa99.leanhome REQUEST_INSTALL_PACKAGES default", ApkFiles.DISALLOW_INSTALL);
    }

    static void testName() {
        T.eq("a.apk", ApkFiles.name("/sdcard/Download/a.apk"));
    }

    static void testInstallResult() {
        T.eq("it's made for a different kind of device",
                ApkFiles.failure("Failure [INSTALL_FAILED_NO_MATCHING_ABIS: Failed to extract native libraries, res=-113]"));
        T.eq("INSTALL_FAILED_OTHER", ApkFiles.failure("Failure [INSTALL_FAILED_OTHER]"));
    }
}
