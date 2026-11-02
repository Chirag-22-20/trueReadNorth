package com.sujanix.truereadlink.data.repository

/** OCR status sent with a reading (see UserRepository.prepareRecord). */
internal object UploadStatus {

    /**
     * The status saved when the reader confirmed the reading ("Passed" / "Failed") and its
     * exception, or [analyse] when nothing was saved (rows from older app versions).
     */
    fun keepSaved(saved: String, savedException: String, analyse: () -> Pair<String, String>): Pair<String, String> =
        if (saved == "Passed" || saved == "Failed") saved to savedException else analyse()
}
