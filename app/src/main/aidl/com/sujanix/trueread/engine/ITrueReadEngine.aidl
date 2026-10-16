package com.sujanix.trueread.engine;

interface ITrueReadEngine {
    String healthCheck();

     String processReading(String imagePath);

     boolean classifyImage(String imagePath);

     boolean checkMeterDirty(String imagePath);

    String processReadingV2(String imagePath);
}
