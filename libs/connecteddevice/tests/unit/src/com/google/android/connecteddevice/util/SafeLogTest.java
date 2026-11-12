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

package com.google.android.connecteddevice.util;

import static com.google.common.truth.Truth.assertThat;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SafeLogTest {

  @Test
  public void logv_varargs_formatsMessage() {
    String tag = "TestTagV";
    String format = "Hello %s %d";
    SafeLog.logv(tag, format, "World", 42);

    byte[] logBytes = Logger.getLogger().toByteArray();
    String logString = new String(logBytes);
    assertThat(logString).contains("Hello World 42");
  }

  @Test
  public void logi_varargs_formatsMessage() {
    String tag = "TestTagI";
    String format = "Hello %s %d";
    SafeLog.logi(tag, format, "World", 42);

    byte[] logBytes = Logger.getLogger().toByteArray();
    String logString = new String(logBytes);
    assertThat(logString).contains("Hello World 42");
  }

  @Test
  public void logd_varargs_formatsMessage() {
    String tag = "TestTagD";
    String format = "Hello %s %d";
    SafeLog.logd(tag, format, "World", 42);

    byte[] logBytes = Logger.getLogger().toByteArray();
    String logString = new String(logBytes);
    assertThat(logString).contains("Hello World 42");
  }

  @Test
  public void logw_varargs_formatsMessage() {
    String tag = "TestTagW";
    String format = "Hello %s %d";
    SafeLog.logw(tag, format, "World", 42);

    byte[] logBytes = Logger.getLogger().toByteArray();
    String logString = new String(logBytes);
    assertThat(logString).contains("Hello World 42");
  }

  @Test
  public void loge_varargs_formatsMessage() {
    String tag = "TestTagE";
    String format = "Hello %s %d";
    SafeLog.loge(tag, format, "World", 42);

    byte[] logBytes = Logger.getLogger().toByteArray();
    String logString = new String(logBytes);
    assertThat(logString).contains("Hello World 42");
  }

  @Test
  public void loge_varargs_withException_formatsMessage() {
    String tag = "TestTagEEx";
    String format = "Hello %s %d";
    Exception exception = new Exception("TestException");
    SafeLog.loge(tag, exception, format, "World", 42);

    byte[] logBytes = Logger.getLogger().toByteArray();
    String logString = new String(logBytes);
    assertThat(logString).contains("Hello World 42");
    assertThat(logString).contains("TestException");
  }
}
