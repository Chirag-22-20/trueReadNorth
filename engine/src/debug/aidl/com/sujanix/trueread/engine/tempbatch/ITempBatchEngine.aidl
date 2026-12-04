package com.sujanix.trueread.engine.tempbatch;

// TEMPORARY (23 Nov 2026), debug only. Keep identical in app/ and engine/.
interface ITempBatchEngine {
    /** Local models only. JSON object of every field, or {"error":"...","not_ready":true}. */
    String readLocal(in ParcelFileDescriptor image);
    /** Reading API only, one attempt. JSON object: http_code, time_ms, error, raw_response. */
    String readApi(in ParcelFileDescriptor image);
}
