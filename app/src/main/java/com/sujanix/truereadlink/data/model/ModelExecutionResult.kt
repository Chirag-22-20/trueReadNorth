/* Copyright 2021 The TensorFlow Authors. All Rights Reserved.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
==============================================================================
*/

package com.sujanix.truereadlink.data.model

import android.graphics.Bitmap

/**
 * Represents the result of a model execution process.
 *
 * This data class encapsulates the outcome of running a model, including the annotated image
 * as a bitmap, execution logs, and the meter reading result.
 *
 * @property bitmapResult The annotated image in the form of a [Bitmap] that was processed by the model.
 * @property executionLog A string containing information, logs, and error messages generated during the model execution.
 * @property reading The meter reading result obtained from the model. This is optional and may be null if the reading was not successfully extracted.
 */
data class ModelExecutionResult(
  val bitmapResult: Bitmap, // Annotated image
  val executionLog: String, // Info, logs and error messages
  var reading: String?, // Meter reading
  var parameter : String?
)
