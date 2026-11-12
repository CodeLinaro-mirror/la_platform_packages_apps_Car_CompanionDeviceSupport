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
import java.util.Locale;

/** Convenience logging methods that respect allow list tags. */
public class SafeLog {

  private static final boolean LOCAL_MODE = false;

  private SafeLog() {}

  private static boolean isLoggable(String tag, int level) {
    return LOCAL_MODE || Log.isLoggable(tag, level);
  }

  /** Log message if tag is allow listed for {@code Log.VERBOSE}. */
  public static void logv(String tag, String message) {
    if (!isLoggable(tag, Log.VERBOSE)) {
      return;
    }
    Log.v(tag, message);
    Logger.getLogger().verbose(tag, message);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.VERBOSE}. */
  @FormatMethod
  public static void logv(String tag, String format, Object... args) {
    if (!isLoggable(tag, Log.VERBOSE)) {
      return;
    }
    String message =
        (args == null || args.length == 0) ? format : String.format(Locale.ROOT, format, args);
    Log.v(tag, message);
    Logger.getLogger().verbose(tag, message);
  }

  /** Log message if tag is allow listed for {@code Log.INFO}. */
  public static void logi(String tag, String message) {
    if (!isLoggable(tag, Log.INFO)) {
      return;
    }
    Log.i(tag, message);
    Logger.getLogger().info(tag, message);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.INFO}. */
  @FormatMethod
  public static void logi(String tag, String format, Object... args) {
    if (!isLoggable(tag, Log.INFO)) {
      return;
    }
    String message =
        (args == null || args.length == 0) ? format : String.format(Locale.ROOT, format, args);
    Log.i(tag, message);
    Logger.getLogger().info(tag, message);
  }

  /** Log message if tag is allow listed for {@code Log.DEBUG}. */
  public static void logd(String tag, String message) {
    if (!isLoggable(tag, Log.DEBUG)) {
      return;
    }
    Log.d(tag, message);
    Logger.getLogger().debug(tag, message);
  }

  /** Log message and optional exception if tag is allow listed for {@code Log.DEBUG}. */
  public static void logd(String tag, String message, @Nullable Throwable exception) {
    if (!isLoggable(tag, Log.DEBUG)) {
      return;
    }
    Log.d(tag, message, exception);
    Logger.getLogger().debug(tag, message);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.DEBUG}. */
  @FormatMethod
  public static void logd(String tag, String format, Object... args) {
    if (!isLoggable(tag, Log.DEBUG)) {
      return;
    }
    String message =
        (args == null || args.length == 0) ? format : String.format(Locale.ROOT, format, args);
    Log.d(tag, message);
    Logger.getLogger().debug(tag, message);
  }

  /** Log message if tag is allow listed for {@code Log.WARN}. */
  public static void logw(String tag, String message) {
    if (!isLoggable(tag, Log.WARN)) {
      return;
    }
    Log.w(tag, message);
    Logger.getLogger().warn(tag, message);
  }

  /** Log message and optional exception if tag is allow listed for {@code Log.WARN}. */
  public static void logw(String tag, String message, @Nullable Throwable exception) {
    if (!isLoggable(tag, Log.WARN)) {
      return;
    }
    Log.w(tag, message, exception);
    Logger.getLogger().warn(tag, message);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.WARN}. */
  @FormatMethod
  public static void logw(String tag, String format, Object... args) {
    if (!isLoggable(tag, Log.WARN)) {
      return;
    }
    String message =
        (args == null || args.length == 0) ? format : String.format(Locale.ROOT, format, args);
    Log.w(tag, message);
    Logger.getLogger().warn(tag, message);
  }

  /** Log message if tag is allow listed for {@code Log.ERROR}. */
  public static void loge(String tag, String message) {
    // Cast to type to avoid confusion with method with varargs.
    loge(tag, message, (Throwable) null);
  }

  /** Log message with varargs if tag is allow listed for {@code Log.ERROR}. */
  @FormatMethod
  public static void loge(String tag, String format, Object... args) {
    if (!isLoggable(tag, Log.ERROR)) {
      return;
    }
    String message =
        (args == null || args.length == 0) ? format : String.format(Locale.ROOT, format, args);
    Log.e(tag, message);
    Logger.getLogger().error(tag, message);
  }

  /** Log message and optional exception if tag is allow listed for {@code Log.ERROR}. */
  public static void loge(String tag, String message, @Nullable Throwable exception) {
    if (!isLoggable(tag, Log.ERROR)) {
      return;
    }
    Log.e(tag, message, exception);
    Exception logException =
        (exception == null || exception instanceof Exception)
            ? (Exception) exception
            : new Exception(exception);
    Logger.getLogger().error(tag, message, logException);
  }

  /** Log message and exception with varargs if tag is allow listed for {@code Log.ERROR}. */
  @FormatMethod
  public static void loge(
      String tag, @Nullable Throwable exception, String format, Object... args) {
    if (!isLoggable(tag, Log.ERROR)) {
      return;
    }
    String message =
        (args == null || args.length == 0) ? format : String.format(Locale.ROOT, format, args);
    Log.e(tag, message, exception);
    Exception logException =
        (exception == null || exception instanceof Exception)
            ? (Exception) exception
            : new Exception(exception);
    Logger.getLogger().error(tag, message, logException);
  }
}
