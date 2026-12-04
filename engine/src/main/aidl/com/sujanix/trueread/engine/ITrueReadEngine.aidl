package com.sujanix.trueread.engine;

// Keep this file identical in app/ and engine/. Only ever APPEND new methods at the end:
// transaction codes follow declaration order, and an older Engine must keep working with a
// newer app (an unknown method then returns null on the client).
interface ITrueReadEngine {
    String healthCheck();

    String processReading(String imagePath);

    boolean classifyImage(String imagePath);

    boolean checkMeterDirty(String imagePath);

    String processReadingV2(String imagePath);

    /** JSON: engine state + installed version of each model. Added in Engine versionCode 3. */
    String getModelStatus();

    /** processReadingV2 + a 6th field: local or api (successful readings only). Added in Engine versionCode 4. */
    String processReadingV3(String imagePath);

    /** processReadingV3 + meter_dirty true/false, as JSON. Added 3 Nov 2026 (Engine renumbered to versionCode 1). */
    String processReadingV4(String imagePath);

    /**
     * Which app is calling: "sb" (South, sbfg) or "nb" (North, nbfg). The Engine reads that
     * entry of Remote Config new_meter_processing_mode. One-way: the app does not wait, and an
     * older Engine without this call ignores it. Added 2 Dec 2026.
     */
    oneway void setDiscom(String discom);

    /**
     * setDiscom(discom) then processReadingV4(imagePath) in one call, so the reading always uses
     * this app's entry (nb -> nbfg, sb -> sbfg). Same JSON as processReadingV4. An Engine without
     * it answers null; the app then falls back to setDiscom + processReadingV4. Added 2 Dec 2026.
     */
    String processReadingV5(String imagePath, String discom);
}
