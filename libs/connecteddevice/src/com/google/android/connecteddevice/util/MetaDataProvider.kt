/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.android.connecteddevice.util

/** Interface providing access to the service's meta data. */
interface MetaDataProvider {
  /**
   * Return a string from the service's meta-data, or default value if no meta-data matches the
   * provided name.
   */
  fun getMetaString(name: String, defaultValue: String): String

  /**
   * Return a boolean from the service's meta-data, or default value if no meta-data matches the
   * provided name.
   */
  fun getMetaBoolean(name: String, defaultValue: Boolean): Boolean

  /**
   * Return an integer from the service's meta-data, or default value if no meta-data matches the
   * provided name.
   */
  fun getMetaInt(name: String, defaultValue: Int): Int

  /**
   * Return a string array from the service's meta-data, or default value if no meta-data matches
   * the provided name.
   */
  fun getMetaStringArray(
    name: String,
    defaultValue: Array<String>,
  ): Array<String>
}
