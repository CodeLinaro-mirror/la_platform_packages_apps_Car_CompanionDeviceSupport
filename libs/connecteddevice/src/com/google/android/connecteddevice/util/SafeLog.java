/*
 * Copyright (C) 2020 The Android Open Source Project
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

package com.google.android.connecteddevice.util;

import android.util.Log;
import androidx.annotation.Nullable;
import com.google.errorprone.annotations.FormatMethod;
import com.google.errorprone.annotations.FormatString;

/** Convenience logging methods that respect allow list tags. */
public class SafeLog {

  private static final boolean LOCAL_MODE = true;

  private SafeLog() {}

  /** Log message if tag is allow listed for {@code Log.VERBOSE}. */
  public static void logv(String tag, String message) {
    if (LOCAL_MODE || Log.isLoggable(tag, Log.VERBOSE)) {
      Log.v(tag, message);
    }
    Logger.getLogger().verbose(tag, message);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.VERBOSE}. */
  @FormatMethod
  public static void logv(String tag, String format, Object... args) {
    String message = (args == null || args.length == 0) ? format : String.format(format, args);
    if (LOCAL_MODE || Log.isLoggable(tag, Log.VERBOSE)) {
      Log.v(tag, message);
    }
    Logger.getLogger().verbose(tag, message);
  }

  /** Log message if tag is allow listed for {@code Log.INFO}. */
  public static void logi(String tag, String message) {
    if (LOCAL_MODE || Log.isLoggable(tag, Log.INFO)) {
      Log.i(tag, message);
    }
    Logger.getLogger().info(tag, message);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.INFO}. */
  @FormatMethod
  public static void logi(String tag, String format, Object... args) {
    String message = (args == null || args.length == 0) ? format : String.format(format, args);
    if (LOCAL_MODE || Log.isLoggable(tag, Log.INFO)) {
      Log.i(tag, message);
    }
    Logger.getLogger().info(tag, message);
  }

  /** Log message if tag is allow listed for {@code Log.DEBUG}. */
  public static void logd(String tag, String message) {
    if (LOCAL_MODE || Log.isLoggable(tag, Log.DEBUG)) {
      Log.d(tag, message);
    }
    Logger.getLogger().debug(tag, message);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.DEBUG}. */
  @FormatMethod
  public static void logd(String tag, String format, Object... args) {
    String message = (args == null || args.length == 0) ? format : String.format(format, args);
    if (LOCAL_MODE || Log.isLoggable(tag, Log.DEBUG)) {
      Log.d(tag, message);
    }
    Logger.getLogger().debug(tag, message);
  }

  /** Log message if tag is allow listed for {@code Log.WARN}. */
  public static void logw(String tag, String message) {
    if (LOCAL_MODE || Log.isLoggable(tag, Log.WARN)) {
      Log.w(tag, message);
    }
    Logger.getLogger().warn(tag, message);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.WARN}. */
  @FormatMethod
  public static void logw(String tag, String format, Object... args) {
    String message = (args == null || args.length == 0) ? format : String.format(format, args);
    if (LOCAL_MODE || Log.isLoggable(tag, Log.WARN)) {
      Log.w(tag, message);
    }
    Logger.getLogger().warn(tag, message);
  }

  /** Log message if tag is allow listed for {@code Log.ERROR}. */
  public static void loge(String tag, String message) {
    // Cast to type to avoid confusion with method with varargs.
    loge(tag, message, (Exception) null);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.ERROR}. */
  @FormatMethod
  public static void loge(String tag, String format, Object... args) {
    String message = (args == null || args.length == 0) ? format : String.format(format, args);
    if (LOCAL_MODE || Log.isLoggable(tag, Log.ERROR)) {
      Log.e(tag, message);
    }
    Logger.getLogger().error(tag, message);
  }

  /** Log message and optional exception if tag is allow listed for {@code Log.ERROR}. */
  public static void loge(String tag, String message, @Nullable Exception exception) {
    if (LOCAL_MODE || Log.isLoggable(tag, Log.ERROR)) {
      Log.e(tag, message, exception);
    }
    Logger.getLogger().error(tag, message, exception);
  }

  /** Log message and exception with varargs if tag is allow listed for {@code Log.ERROR}. */
  @FormatMethod
  public static void loge(
      String tag, @Nullable Exception exception, String format, Object... args) {
    String message = (args == null || args.length == 0) ? format : String.format(format, args);
    if (LOCAL_MODE || Log.isLoggable(tag, Log.ERROR)) {
      Log.e(tag, message, exception);
    }
    Logger.getLogger().error(tag, message, exception);
  }
}
