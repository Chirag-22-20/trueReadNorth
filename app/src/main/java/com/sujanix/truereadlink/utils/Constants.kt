package com.sujanix.truereadlink.utils

object Constants {
        const val NEW_APK_URL = "https://true-read.com/trueread/apk2/download.php"

        // AWS credentials were hardcoded here. They now come from BuildConfig
        // (local.properties `aws.accessKey` / `aws.secretKey`, or CI env vars) — see S3Uploader.
}
