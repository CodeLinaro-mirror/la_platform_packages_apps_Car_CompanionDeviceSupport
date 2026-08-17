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

package com.google.android.connecteddevice.transport.ble;

import static com.google.android.connecteddevice.util.SafeLog.logd;
import static com.google.android.connecteddevice.util.SafeLog.loge;
import static com.google.android.connecteddevice.util.SafeLog.logi;
import static com.google.android.connecteddevice.util.SafeLog.logw;

import android.Manifest.permission;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattServerCallback;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import androidx.annotation.VisibleForTesting;
import androidx.core.content.ContextCompat;
import com.google.android.connecteddevice.transport.ble.testable.BluetoothGattServerHandler;
import com.google.android.connecteddevice.transport.ble.testable.BluetoothManagerHandler;
import com.google.android.connecteddevice.util.ByteUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** An implementation that uses Android platform API for BLE peripheral operations. */
public class OnDeviceBlePeripheralManager extends BlePeripheralManager {
  private static final String TAG = "OnDeviceBlePeripheralManager";

  private static final int BLE_RETRY_LIMIT = 5;
  private static final int BLE_RETRY_INTERVAL_MS = 1000;

  private static final int GATT_SERVER_RETRY_LIMIT = 20;
  private static final int GATT_SERVER_RETRY_DELAY_MS = 200;

  private static final int DISCONNECT_TIMEOUT_MS = 2000;

  private final Handler handler;

  private final Context context;
  private final AtomicReference<BluetoothGattServerHandler> gattServer = new AtomicReference<>();
  private final AtomicReference<BluetoothLeAdvertiser> advertiser = new AtomicReference<>();
  private final AtomicReference<BluetoothDevice> connectedDevice = new AtomicReference<>();
  private final BluetoothManagerHandler bluetoothManager;

  // Force disconnect callback after a timeout since gattServer.cancelConnection()
  // does not guarantee a connection state change callback (e.g. b/149457399).
  private final Runnable delayedDisconnectRunnable =
      () -> {
        BluetoothDevice device = connectedDevice.getAndSet(null);
        if (device != null) {
          logw(
              TAG,
              "Disconnect timeout reached for device %s. Force clean up.",
              device.getAddress());
          clearListeners();
          for (Callback callback : callbacks) {
            callback.onRemoteDeviceDisconnected();
          }
        }
      };

  private int mtuSize = 20;

  private int advertiserStartCount;
  private int gattServerRetryStartCount;
  private AdvertiseCallback advertiseCallback;

  public OnDeviceBlePeripheralManager(Context context) {
    this(context, new BluetoothManagerHandler(context));
  }

  @VisibleForTesting
  public OnDeviceBlePeripheralManager(Context context, BluetoothManagerHandler bluetoothManager) {
    this.context = context;
    this.bluetoothManager = bluetoothManager;
    handler = new Handler(this.context.getMainLooper());
  }

  /**
   * Returns the current MTU size.
   *
   * @return The size of the MTU in bytes.
   */
  @Override
  public int getMtuSize() {
    return mtuSize;
  }

  /**
   * Starts the GATT server with the given {@link BluetoothGattService} and begins advertising.
   *
   * <p>It is possible that BLE service is still in TURNING_ON state when this method is invoked.
   * Therefore, several retries will be made to ensure advertising is started.
   *
   * @param service {@link BluetoothGattService} that will be discovered by clients
   * @param advertiseData {@link AdvertiseData} data to advertise
   * @param scanResponse {@link AdvertiseData} scan response
   * @param advertiseCallback {@link AdvertiseCallback} callback for advertiser
   */
  @Override
  public void startAdvertising(
      BluetoothGattService service,
      AdvertiseData advertiseData,
      AdvertiseData scanResponse,
      AdvertiseCallback advertiseCallback) {
    logd(TAG, "Request to start advertising with service " + service.getUuid() + ".");
    if (!context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        || !bluetoothManager.getAdapter().isMultipleAdvertisementSupported()) {
      loge(TAG, "Attempted to start advertising, but system does not fully support BLE. Aborting.");
      return;
    }
    if (missingPermissionsForBleConnection()) {
      loge(TAG, "Required Bluetooth permissions not granted. Aborting.");
      return;
    }
    // Clears previous session before starting advertising.
    stopAdvertisement();
    this.advertiseCallback = advertiseCallback;
    gattServerRetryStartCount = 0;
    openGattServerAndStartAdvertising(service, advertiseData, scanResponse);
  }

  /** Returns `true` if any of the required Bluetooth permissions is missing. */
  private boolean missingPermissionsForBleConnection() {
    List<String> requiredPermissions = new ArrayList<>();
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      requiredPermissions.add(permission.BLUETOOTH_ADVERTISE);
      requiredPermissions.add(permission.BLUETOOTH_CONNECT);
    }
    for (String permission : requiredPermissions) {
      if (ContextCompat.checkSelfPermission(context, permission)
          != PackageManager.PERMISSION_GRANTED) {
        loge(TAG, "Missing required permission: " + permission + ".");
        return true;
      }
    }
    return false;
  }

  private void openGattServerAndStartAdvertising(
      BluetoothGattService service, AdvertiseData advertiseData, AdvertiseData scanResponse) {
    // Only open one Gatt server.
    if (this.gattServer.get() == null) {
      BluetoothGattServerHandler newGatt = bluetoothManager.openGattServer(gattServerCallback);
      if (newGatt != null) {
        this.gattServer.set(newGatt);
        logd(TAG, "Gatt Server created, retry count: " + gattServerRetryStartCount);
        gattServerRetryStartCount = 0;
      } else if (gattServerRetryStartCount < GATT_SERVER_RETRY_LIMIT) {
        logw(
            TAG,
            "Failed to create Gatt server now, retry in " + GATT_SERVER_RETRY_DELAY_MS + "ms.");
        gattServerRetryStartCount++;
        handler.postDelayed(
            () -> openGattServerAndStartAdvertising(service, advertiseData, scanResponse),
            GATT_SERVER_RETRY_DELAY_MS);
        return;
      } else {
        loge(TAG, "Gatt server not created - exceeded retry limit.");
        return;
      }
    }
    BluetoothGattServerHandler gattServer = this.gattServer.get();

    gattServer.clearServices();
    gattServer.addService(service);
    AdvertiseSettings settings =
        new AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .build();
    advertiserStartCount = 0;
    startAdvertisingInternally(settings, advertiseData, scanResponse, advertiseCallback);
  }

  /**
   * Stops the GATT server from advertising.
   *
   * @param advertiseCallback The callback that is associated with the advertisement.
   */
  @Override
  public void stopAdvertising(AdvertiseCallback advertiseCallback) {
    BluetoothLeAdvertiser advertiser = this.advertiser.getAndSet(null);
    if (advertiser != null) {
      advertiser.stopAdvertising(advertiseCallback);
      logd(TAG, "Advertising stopped.");
    }
  }

  /** Notifies the characteristic change via {@link BluetoothGattServerHandler} */
  @Override
  public void notifyCharacteristicChanged(
      BluetoothGattCharacteristic characteristic, boolean confirm) {
    BluetoothGattServerHandler gattServer = this.gattServer.get();
    if (gattServer == null) {
      return;
    }
    BluetoothDevice device = connectedDevice.get();
    if (device == null) {
      loge(TAG, "notifyCharacteristicChanged failed: no connected device");
      return;
    }

    if (!gattServer.notifyCharacteristicChanged(device, characteristic, confirm)) {
      loge(TAG, "notifyCharacteristicChanged failed");
    }
  }

  private void stopAdvertisement() {
    logd(TAG, "Stop Gatt server advertisement.");
    if (advertiseCallback != null) {
      stopAdvertising(advertiseCallback);
      advertiseCallback = null;
    }
    BluetoothGattServerHandler gattServer = this.gattServer.get();
    if (gattServer != null) {
      gattServer.clearServices();
    }
  }

  @Override
  public void disconnect() {
    BluetoothGattServerHandler gattServer = this.gattServer.get();
    if (gattServer == null) {
      logw(TAG, "BluetoothGattServer was null. Ignore the disconnect request.");
      return;
    }
    BluetoothDevice device = connectedDevice.get();
    if (device != null) {
      logd(TAG, "Canceling connection on currently connected device.");
      gattServer.cancelConnection(device);
      handler.postDelayed(delayedDisconnectRunnable, DISCONNECT_TIMEOUT_MS);
    } else {
      logd(TAG, "No device currently connected. Ignore the disconnect request.");
    }
  }


  /**
   * Cleans up the BLE GATT server state. This will clear all the callbacks registered with the
   * {@code gattServer}.
   */
  @Override
  public void cleanup() {
    super.cleanup();

    logd(TAG, "Cleaning up manager.");
    stopAdvertisement();
    disconnect();
    BluetoothGattServerHandler gattServer = this.gattServer.getAndSet(null);

    if (gattServer == null) {
      logw(TAG, "BluetoothGattServer was null. Connection has already been cleaned up.");
      return;
    }
    logd(TAG, "Closing gatt server.");
    gattServer.close();
  }

  private void startAdvertisingInternally(
      AdvertiseSettings settings,
      AdvertiseData advertisement,
      AdvertiseData scanResponse,
      AdvertiseCallback advertiseCallback) {
    BluetoothAdapter adapter = bluetoothManager.getAdapter();
    if (adapter != null) {
      advertiser.compareAndSet(null, adapter.getBluetoothLeAdvertiser());
    }
    BluetoothLeAdvertiser advertiser = this.advertiser.get();
    if (advertiser != null) {
      logd(TAG, "Advertiser created, retry count: " + advertiserStartCount);
      advertiser.startAdvertising(settings, advertisement, scanResponse, advertiseCallback);
      advertiserStartCount = 0;
    } else if (advertiserStartCount < BLE_RETRY_LIMIT) {
      handler.postDelayed(
          () ->
              startAdvertisingInternally(settings, advertisement, scanResponse, advertiseCallback),
          BLE_RETRY_INTERVAL_MS);
      advertiserStartCount += 1;
    } else {
      loge(TAG, "Cannot start BLE Advertisement. Advertise Retry count: " + advertiserStartCount);
    }
  }

  private boolean isRecognizedDevice(BluetoothDevice device) {
    // Classically paired device will use their true MAC address, which will not match
    // the cached BLE device with RPA. We always accept messages from a classically paired device.
    return device.equals(connectedDevice.get())
        || device.getBondState() == BluetoothDevice.BOND_BONDED;
  }

  private final BluetoothGattServerCallback gattServerCallback =
      new BluetoothGattServerCallback() {
        @Override
        public void onConnectionStateChange(BluetoothDevice device, int status, int newState) {
          logd(TAG, "onConnectionStateChange: status: %d; newState: %d", status, newState);
          if (status != BluetoothGatt.GATT_SUCCESS) {
            logd(TAG, "Unsuccessful status %d with state of %d. Ignored", status, newState);
            return;
          }
          switch (newState) {
            case BluetoothProfile.STATE_CONNECTED -> {
              logd(TAG, "BLE Connection State Change: CONNECTED, Device: %s", device.getAddress());

              BluetoothDevice currentDevice = connectedDevice.get();
              if (currentDevice == null) {
                connectedDevice.set(device);
              } else if (device.getBondState() == BluetoothDevice.BOND_BONDED) {
                // This happens if classic BT is paired after association. We get another
                // device (from classic BT) connected with true MAC address. The cached
                // BluetoothDevice with RPA will no longer work, e.g. IHU cannot send messages
                // to the RPA address. Disconnect GATT so that the reconnection can reconcile the
                // bluetooth addresses.
                logd(TAG, "A bonded device connected while BLE is connected. Disconnect.");
                disconnect();
                return;
              } else if (device.equals(currentDevice)) {
                logd(TAG, "Duplicate connection event. Ignored.");
                return;
              } else {
                logw(
                    TAG,
                    "Device %s connected while %s is already connected. Ignored.",
                    device,
                    currentDevice);
                return;
              }

              // Establish a reverse GATT connection, i.e. server to device. This improves GATT
              // connection stability.
              if (!establishReverseGattConnection(device)) {
                logw(TAG, "Could not connect to device %s. Continue.", device.getAddress());
              }

              for (Callback callback : callbacks) {
                callback.onRemoteDeviceConnected();
              }
            }
            case BluetoothProfile.STATE_DISCONNECTED -> {
              logd(TAG, "Connection state change: DISCONNECTED, Device: %s", device.getAddress());

              if (connectedDevice.get() == null) {
                logd(TAG, "No device connected. Ignore disconnect event.");
                return;
              }

              // If the BLE device is also bonded over classic, and classic disconnects, BLE
              // should also be disconnected. The platform has already consolidated the transports
              // so the BLE connection would also be torn down.
              if (!isRecognizedDevice(device)) {
                logi(TAG, "Ignore disconnection with device %s", device.getAddress());
                return;
              }
              for (Callback callback : callbacks) {
                callback.onRemoteDeviceDisconnected();
              }
              connectedDevice.set(null);
              clearListeners();
            }
            default -> logw(TAG, "Ignore connection state: " + newState);
          }
        }

        @Override
        public void onCharacteristicWriteRequest(
            BluetoothDevice device,
            int requestId,
            BluetoothGattCharacteristic characteristic,
            boolean preparedWrite,
            boolean responseNeeded,
            int offset,
            byte[] value) {
          logd(TAG, "Received a characteristic write request from device %s", device.getAddress());
          if (!isRecognizedDevice(device)) {
            logi(TAG, "Ignore characteristic write request from device %s", device.getAddress());
            return;
          }
          BluetoothGattServerHandler gattServer =
              OnDeviceBlePeripheralManager.this.gattServer.get();
          if (gattServer == null) {
            return;
          }
          logd(TAG, "Send response and notifying all listeners.");
          gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value);
          for (OnCharacteristicWriteListener listener : writeListeners) {
            listener.onCharacteristicWrite(characteristic, value);
          }
        }

        @Override
        public void onCharacteristicReadRequest(
            BluetoothDevice device,
            int requestId,
            int offset,
            BluetoothGattCharacteristic characteristic) {
          logd(TAG, "onCharacteristicReadRequest: " + characteristic.getUuid());
        }

        @Override
        public void onDescriptorWriteRequest(
            BluetoothDevice device,
            int requestId,
            BluetoothGattDescriptor descriptor,
            boolean preparedWrite,
            boolean responseNeeded,
            int offset,
            byte[] value) {
          logd(
              TAG,
              "Write request for descriptor: "
                  + descriptor.getUuid()
                  + "; value: "
                  + ByteUtils.byteArrayToHexString(value));
          if (!isRecognizedDevice(device)) {
            return;
          }
          BluetoothGattServerHandler gattServer =
              OnDeviceBlePeripheralManager.this.gattServer.get();
          if (gattServer == null) {
            return;
          }
          gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value);
        }

        @Override
        public void onDescriptorReadRequest(
            BluetoothDevice device, int requestId, int offset, BluetoothGattDescriptor descriptor) {
          logd(TAG, "onDescriptorReadRequest: " + descriptor.getUuid());
        }

        @Override
        public void onMtuChanged(BluetoothDevice device, int mtu) {
          logd(TAG, "onMtuChanged: " + mtu + " for device " + device.getAddress());

          mtuSize = mtu;

          for (Callback callback : callbacks) {
            callback.onMtuSizeChanged(mtu);
          }
        }

        @Override
        public void onNotificationSent(BluetoothDevice device, int status) {
          if (status != BluetoothGatt.GATT_SUCCESS) {
            loge(TAG, "Notification failed. Device: " + device + ", Status: " + status);
            return;
          }

          logd(
              TAG,
              "Notification sent successfully. Device: %s status: %d. Notifying all listeners.",
              device.getAddress(),
              status);
          for (OnCharacteristicReadListener listener : readListeners) {
            listener.onCharacteristicRead();
          }
        }

        @Override
        public void onServiceAdded(int status, BluetoothGattService service) {
          logd(TAG, "onServiceAdded: status: " + status + " uuid: " + service.getUuid());
        }

        @Override
        public void onExecuteWrite(BluetoothDevice device, int requestId, boolean execute) {
          logd(TAG, "onExecuteWrite: from device " + device);
        }

        @Override
        public void onPhyRead(BluetoothDevice device, int txPhy, int rxPhy, int status) {
          logd(TAG, "onPhyRead: from device " + device);
        }

        @Override
        public void onPhyUpdate(BluetoothDevice device, int txPhy, int rxPhy, int status) {
          logd(TAG, "onPhyUpdate: from device " + device);
        }
      };

  private boolean establishReverseGattConnection(BluetoothDevice device) {
    BluetoothGattServerHandler gattServer = this.gattServer.get();
    if (gattServer == null) {
      loge(TAG, "No GATT server instance while a device connected.");
      return false;
    }

    logi(TAG, "GATT server connecting to %s", device);
    if (!gattServer.connect(device)) {
      loge(TAG, "GATT server reverse connection failed. Ignored.");
    }
    return true;
  }
}
