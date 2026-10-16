package com.sujanix.truereadlink.data.model

/**
 * Represents the data for a slide in a presentation or a slideshow.
 *
 * This data class is used to encapsulate information related to each slide, including images and readings.
 *
 * @property image The URL or path of the image associated with the slide, represented as a [String].
 * @property reading The reading value associated with the slide, represented as a [String].
 * @property ocrStatus The Optical Character Recognition (OCR) status of the reading, represented as a [String].
 * @property md The maximum demand value related to the slide, represented as a [String].
 * @property pf The power factor value related to the slide, represented as a [String].
 * @property ocrEx Any exceptions or errors encountered during OCR processing, represented as a [String].
 * @property id The unique identifier for the slide, represented as an [Int] and defaults to 0.
 */
data class SlideData(
    val image: String, // URL or path of the image
    val reading: String, // Reading value for the slide
    val ocrStatus: String, // OCR status of the reading
    val md: String, // Maximum demand value
    val pf: String, // Power factor value
    val ocrEx: String, // OCR exceptions or errors
    val id: Int = 0 // Unique identifier for the slide
)
