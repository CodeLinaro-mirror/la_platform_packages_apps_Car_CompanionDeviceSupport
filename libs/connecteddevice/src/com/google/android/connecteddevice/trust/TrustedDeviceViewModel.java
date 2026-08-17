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

package com.google.android.connecteddevice.trust;

import static com.google.android.connecteddevice.trust.TrustedDeviceConstants.TRUSTED_DEVICE_ERROR_NO_CONNECTION;
import static com.google.android.connecteddevice.trust.TrustedDeviceConstants.TRUSTED_DEVICE_ERROR_UNEXPECTED_STATE;
import static com.google.android.connecteddevice.util.SafeLog.logd;
import static com.google.android.connecteddevice.util.SafeLog.loge;

import android.app.ActivityManager;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.RemoteException;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.google.android.connecteddevice.api.CompanionConnector;
import com.google.android.connecteddevice.api.Connector;
import com.google.android.connecteddevice.api.IDeviceAssociationCallback;
import com.google.android.connecteddevice.api.IOnAssociatedDevicesRetrievedListener;
import com.google.android.connecteddevice.model.AssociatedDevice;
import com.google.android.connecteddevice.model.ConnectedDevice;
import com.google.android.connecteddevice.trust.api.IOnTrustedDevicesRetrievedListener;
import com.google.android.connecteddevice.trust.api.ITrustedDeviceCallback;
import com.google.android.connecteddevice.trust.api.ITrustedDeviceEnrollmentCallback;
import com.google.android.connecteddevice.trust.api.ITrustedDeviceManager;
import com.google.android.connecteddevice.trust.api.TrustedDevice;
import java.util.List;

/** ViewModel that powers the Trusted Device views. */
public class TrustedDeviceViewModel extends AndroidViewModel {
  private static final String TAG = "TrustedDeviceViewModel";

  /** State of device association. */
  public static class AssociationState {
    /** Types of association state. */
    public enum Type {
      /** No associated device found. */
      NOT_ASSOCIATED,
      /** Associated device found. */
      ASSOCIATED
    }

    private final Type type;
    @Nullable private final AssociatedDevice device;

    /**
     * Creates a new AssociationState.
     *
     * @param type The type of association state.
     * @param device The associated device, or {@code null} if not associated.
     */
    public AssociationState(Type type, @Nullable AssociatedDevice device) {
      this.type = type;
      this.device = device;
    }

    /** Returns the type of association state. */
    public Type getType() {
      return type;
    }

    /** Returns the associated device, or {@code null} if not associated. */
    @Nullable
    public AssociatedDevice getDevice() {
      return device;
    }
  }

  /** State of trusted device enrollment. */
  public enum EnrollmentState {
    /** No enrollment in progress. */
    NONE,
    /** Waiting for the user to set up a lock screen password. */
    WAITING_FOR_PASSWORD_SETUP,
    /** Enrollment is in progress. */
    IN_PROGRESS,
    /** Waiting for the user to verify their credential. */
    CREDENTIAL_PENDING,
    /** Enrollment has finished successfully. */
    FINISHED
  }

  private final MutableLiveData<List<TrustedDevice>> trustedDevices = new MutableLiveData<>();
  private final MutableLiveData<AssociationState> associationState = new MutableLiveData<>();
  private final MutableLiveData<Integer> enrollmentError = new MutableLiveData<>(null);
  private final MutableLiveData<EnrollmentState> enrollmentState =
      new MutableLiveData<>(EnrollmentState.NONE);
  private final MutableLiveData<Boolean> isCurrentAssociatedDeviceRemoved =
      new MutableLiveData<>(false);

  private ITrustedDeviceManager trustedDeviceManager;
  private final Connector connector;

  /**
   * Creates a new TrustedDeviceViewModel.
   *
   * @param application The application context.
   */
  public TrustedDeviceViewModel(@NonNull Application application) {
    super(application);
    Intent intent = new Intent(application, TrustedDeviceManagerService.class);
    getApplication().bindService(intent, serviceConnection, /* flags= */ 0);
    this.connector =
        new CompanionConnector(
            application, /* isForegroundProcess= */ true, /* userType= */ Connector.USER_TYPE_ALL);
  }

  /**
   * Creates a new TrustedDeviceViewModel for testing.
   *
   * @param application The application context.
   * @param trustedDeviceManager The mocked TrustedDeviceManager.
   * @param connector The mocked Connector.
   */
  @VisibleForTesting
  TrustedDeviceViewModel(
      @NonNull Application application,
      @NonNull ITrustedDeviceManager trustedDeviceManager,
      @NonNull Connector connector) {
    super(application);
    this.trustedDeviceManager = trustedDeviceManager;
    this.connector = connector;
    registerCallbacks();
    updateTrustedDevicesFromServer();
    updateAssociatedDeviceFromServer();
  }

  private void updateTrustedDevicesFromServer() {
    if (trustedDeviceManager == null) {
      loge(TAG, "Server not connected when attempting to retrieve trusted devices.");
      return;
    }
    IOnTrustedDevicesRetrievedListener onTrustedDevicesRetrievedListener =
        new IOnTrustedDevicesRetrievedListener.Stub() {
          @Override
          public void onTrustedDevicesRetrieved(List<TrustedDevice> devices) {
            trustedDevices.postValue(devices);
            logd(TAG, "on trusted devices retrieved.");
          }
        };
    try {
      trustedDeviceManager.retrieveTrustedDevicesForActiveUser(onTrustedDevicesRetrievedListener);
    } catch (RemoteException e) {
      loge(TAG, "Failed to retrieve trusted devices.", e);
    }
  }

  private void updateAssociatedDeviceFromServer() {
    connector.setCallback(
        new Connector.Callback() {
          @Override
          public void onConnected() {
            logd(TAG, "Connected to CompanionConnector.");
            connector.retrieveAssociatedDevices(
                new IOnAssociatedDevicesRetrievedListener.Stub() {
                  @Override
                  public void onAssociatedDevicesRetrieved(List<AssociatedDevice> devices) {
                    if (devices == null || devices.isEmpty()) {
                      logd(TAG, "No associated devices found.");
                      setAssociatedDevice(null);
                    } else {
                      AssociatedDevice matchedDevice = null;
                      for (AssociatedDevice device : devices) {
                        if (isDeviceForCurrentUser(device)) {
                          // There can only be one device per user so it's safe to take the first.
                          matchedDevice = device;
                          break;
                        }
                      }
                      if (matchedDevice == null) {
                        logd(TAG, "No associated devices found for current user.");
                        setAssociatedDevice(null);
                      } else {
                        logd(TAG, "Setting associated device: " + matchedDevice.getName());
                        setAssociatedDevice(matchedDevice);
                      }
                    }
                  }
                });
          }

          @Override
          public void onAssociatedDeviceAdded(AssociatedDevice device) {
            logd(TAG, "onAssociatedDeviceAdded: " + device.getName());
            if (isDeviceForCurrentUser(device)) {
              logd(TAG, "Setting associated device: " + device.getName());
              setAssociatedDevice(device);
            }
          }

          @Override
          public void onFailedToConnect() {
            loge(TAG, "Failed to connect to CompanionConnector.");
          }
        });
    connector.connect();
  }

  private boolean isDeviceForCurrentUser(AssociatedDevice device) {
    return device != null && device.getUserId() == ActivityManager.getCurrentUser();
  }

  /**
   * Set trusted devices.
   *
   * @param devices Trusted devices.
   */
  void setTrustedDevices(@NonNull List<TrustedDevice> devices) {
    trustedDevices.postValue(devices);
  }

  /**
   * Set current associated device state.
   *
   * @param device Associated device, or null if not associated.
   */
  void setAssociatedDevice(@Nullable AssociatedDevice device) {
    if (device == null) {
      associationState.postValue(new AssociationState(AssociationState.Type.NOT_ASSOCIATED, null));
    } else {
      associationState.postValue(new AssociationState(AssociationState.Type.ASSOCIATED, device));
    }
  }

  /** Returns the trusted device list. It will return an empty list if there's no trusted device. */
  public LiveData<List<TrustedDevice>> getTrustedDevices() {
    return trustedDevices;
  }

  /** Returns the current association state. */
  public LiveData<AssociationState> getAssociationState() {
    return associationState;
  }

  /** Returns the enrollment state. */
  public LiveData<EnrollmentState> getEnrollmentState() {
    return enrollmentState;
  }

  /**
   * Returns the enrollment error. Enrollment error will always result in enrollment aborted and
   * enrollment state reset. Caller only needs to do error handling in UI.
   */
  public LiveData<Integer> getEnrollmentError() {
    return enrollmentError;
  }

  /** Returns {@code true} if IHU has no associated device. */
  public LiveData<Boolean> isCurrentAssociatedDeviceRemoved() {
    return isCurrentAssociatedDeviceRemoved;
  }

  /** Resets enrollment state to {@link EnrollmentState#NONE}. */
  public void resetEnrollmentState() {
    enrollmentState.postValue(EnrollmentState.NONE);
  }

  /** Processes trusted device enrollment. */
  public void processEnrollment() {
    switch (enrollmentState.getValue()) {
      case NONE:
        logd(TAG, "Processing new enrollment.");
        processEnrollmentInternal();
        break;
      case WAITING_FOR_PASSWORD_SETUP:
        if (!isDeviceSecure()) {
          loge(TAG, "Device not secure, failed to process enrollment on secure device.");
          abortEnrollment();
          return;
        }
        logd(TAG, "Continue processing enrollment on secure device.");
        processEnrollmentInternal();
        break;
      default:
        loge(
            TAG,
            "Attempted to process enrollment with unexpected state: "
                + enrollmentState.getValue()
                + ", aborting enrollment.");
        abortEnrollment();
        enrollmentError.postValue(TRUSTED_DEVICE_ERROR_UNEXPECTED_STATE);
    }
  }

  /**
   * Must be called when the user has successfully confirmed their credential via lock screen
   * launched by [createConfirmDeviceCredentialIntent]. Otherwise, the enrollment will not proceed.
   */
  public void onCredentialVerified() {
    if (trustedDeviceManager == null) {
      loge(
          TAG,
          "Failed to send credential verification confirmation to TrustedDeviceManager. "
              + "Service not connected.");
      return;
    }
    try {
      trustedDeviceManager.onCredentialVerified();
    } catch (RemoteException e) {
      loge(TAG, "Failed to confirm credential verification.", e);
    }
  }

  /** Aborts enrollment. */
  public void abortEnrollment() {
    if (trustedDeviceManager == null) {
      loge(TAG, "Failed to abort enrollment. service not connected.");
      return;
    }
    try {
      trustedDeviceManager.abortEnrollment();
    } catch (RemoteException e) {
      loge(TAG, "Failed to abort enrollment.", e);
    }
    updateTrustedDevicesFromServer();
    resetEnrollmentState();
  }

  /**
   * Enrolls the given associated device as trusted device.
   *
   * @param device The associated device to be enrolled.
   */
  public void enrollTrustedDevice(AssociatedDevice device) {
    updateTrustedDevicesFromServer();
    attemptInitiatingEnrollment(device);
  }

  /**
   * Disables the given trusted device.
   *
   * @param device The trusted device to disable.
   */
  public void disableTrustedDevice(TrustedDevice device) {
    if (trustedDeviceManager == null) {
      loge(TAG, "Failed to remove trusted device. service not connected.");
      return;
    }
    try {
      trustedDeviceManager.removeTrustedDevice(device);
    } catch (RemoteException e) {
      loge(TAG, "Failed to remove trusted device.", e);
    }
  }

  /** Marks enrollment as finished. */
  public void finishEnrollment() {
    enrollmentState.postValue(EnrollmentState.FINISHED);
  }

  @Override
  protected void onCleared() {
    unregisterCallbacks();
    getApplication().unbindService(serviceConnection);
    trustedDeviceManager = null;
    connector.disconnect();
  }

  private void processEnrollmentInternal() {
    if (trustedDeviceManager == null) {
      loge(TAG, "Failed to process enrollment. TrustedDeviceManager not connected.");
      return;
    }
    enrollmentState.postValue(EnrollmentState.IN_PROGRESS);
    try {
      trustedDeviceManager.processEnrollment(isDeviceSecure());
    } catch (RemoteException e) {
      loge(TAG, "Failed to process enrollment. ", e);
    }
  }

  private void attemptInitiatingEnrollment(AssociatedDevice device) {
    if (!isCompanionDeviceConnected(device.getId())) {
      enrollmentError.postValue(TRUSTED_DEVICE_ERROR_NO_CONNECTION);
      return;
    }
    try {
      trustedDeviceManager.initiateEnrollment(device.getId());
    } catch (RemoteException e) {
      loge(TAG, "Failed to initiate enrollment. ", e);
    }
  }

  private boolean isCompanionDeviceConnected(String deviceId) {
    if (trustedDeviceManager == null) {
      loge(
          TAG,
          "Failed to check connection status for device: " + deviceId + ". Service not connected.");
      return false;
    }
    List<ConnectedDevice> devices;
    try {
      devices = trustedDeviceManager.getActiveUserConnectedDevices();
    } catch (RemoteException e) {
      loge(TAG, "Failed to check connection status for device: " + deviceId, e);
      return false;
    }
    if (devices == null || devices.isEmpty()) {
      return false;
    }
    for (ConnectedDevice device : devices) {
      if (device.getDeviceId().equals(deviceId)) {
        return true;
      }
    }
    return false;
  }

  private boolean isDeviceSecure() {
    KeyguardManager keyguardManager = getApplication().getSystemService(KeyguardManager.class);
    if (keyguardManager == null) {
      loge(TAG, "Unable to get KeyguardManager.");
      return false;
    }
    return keyguardManager.isDeviceSecure();
  }

  private void registerCallbacks() {
    if (trustedDeviceManager == null) {
      loge(TAG, "Server not connected when attempting to register callbacks.");
      return;
    }
    try {
      trustedDeviceManager.registerTrustedDeviceEnrollmentCallback(trustedDeviceEnrollmentCallback);
      trustedDeviceManager.registerTrustedDeviceCallback(trustedDeviceCallback);
      trustedDeviceManager.registerAssociatedDeviceCallback(deviceAssociationCallback);
    } catch (RemoteException e) {
      loge(TAG, "Error registering callbacks.", e);
    }
  }

  private void unregisterCallbacks() {
    if (trustedDeviceManager == null) {
      loge(TAG, "Server not connected when attempting to unregister callbacks.");
      return;
    }
    try {
      trustedDeviceManager.unregisterTrustedDeviceEnrollmentCallback(
          trustedDeviceEnrollmentCallback);
      trustedDeviceManager.unregisterTrustedDeviceCallback(trustedDeviceCallback);
      trustedDeviceManager.unregisterAssociatedDeviceCallback(deviceAssociationCallback);
    } catch (RemoteException e) {
      loge(TAG, "Error unregistering callbacks.", e);
    }
  }

  private final ServiceConnection serviceConnection =
      new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
          logd(TAG, "Successfully connected to TrustedDeviceManager.");
          trustedDeviceManager = ITrustedDeviceManager.Stub.asInterface(service);
          registerCallbacks();
          updateTrustedDevicesFromServer();
          updateAssociatedDeviceFromServer();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
          resetEnrollmentState();
        }
      };

  private final ITrustedDeviceCallback trustedDeviceCallback =
      new ITrustedDeviceCallback.Stub() {
        @Override
        public void onTrustedDeviceAdded(TrustedDevice device) {
          logd(TAG, "Added trusted device: " + device.getDeviceId() + ", update UI elements.");
          updateTrustedDevicesFromServer();
          finishEnrollment();
        }

        @Override
        public void onTrustedDeviceRemoved(TrustedDevice device) {
          logd(TAG, "Removed trusted device: " + device.getDeviceId() + ", update UI elements.");
          updateTrustedDevicesFromServer();
        }
      };

  private final IDeviceAssociationCallback deviceAssociationCallback =
      new IDeviceAssociationCallback.Stub() {
        @Override
        public void onAssociatedDeviceAdded(AssociatedDevice device) {}

        @Override
        public void onAssociatedDeviceRemoved(AssociatedDevice device) {
          AssociationState currentState = associationState.getValue();
          AssociatedDevice currentDevice = currentState != null ? currentState.getDevice() : null;
          if (device.equals(currentDevice)) {
            isCurrentAssociatedDeviceRemoved.postValue(true);
          }
        }

        @Override
        public void onAssociatedDeviceUpdated(AssociatedDevice device) {
          if (device != null) {
            setAssociatedDevice(device);
          }
        }
      };

  private final ITrustedDeviceEnrollmentCallback trustedDeviceEnrollmentCallback =
      new ITrustedDeviceEnrollmentCallback.Stub() {

        // Escrow token is the first message of enrollment. Resetting the state so the manager
        // always accepts new enrollment.
        @Override
        public void onEscrowTokenReceived() {
          resetEnrollmentState();
        }

        @Override
        public void onValidateCredentialsRequest() {
          enrollmentState.postValue(EnrollmentState.CREDENTIAL_PENDING);
        }

        @Override
        public void onTrustedDeviceEnrollmentError(int error) {
          loge(TAG, "Failed to enroll trusted device, encountered error: " + error + ".");
          abortEnrollment();
          enrollmentError.postValue(error);
        }

        @Override
        public void onSecureDeviceRequest() {
          enrollmentState.postValue(EnrollmentState.WAITING_FOR_PASSWORD_SETUP);
        }
      };
}
