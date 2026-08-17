package com.google.android.connecteddevice.trust;

import static com.google.common.truth.Truth.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.robolectric.Shadows.shadowOf;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.Context;
import android.os.RemoteException;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.connecteddevice.trust.api.IOnTrustedDeviceEnrollmentNotificationCallback;
import com.google.android.connecteddevice.trust.api.ITrustedDeviceManager;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowKeyguardManager;
import org.robolectric.shadows.ShadowNotificationManager;

@RunWith(RobolectricTestRunner.class)
public class TrustedDeviceUiDelegateServiceTest {
  @Rule public MockitoRule initRule = MockitoJUnit.rule();

  private Context context;
  private ShadowApplication application;
  private ServiceController<TrustedDeviceUiDelegateService> controller;
  private TrustedDeviceUiDelegateService service;
  private ShadowNotificationManager shadowNotificationManager;
  private ShadowKeyguardManager shadowKeyguardManager;

  @Mock private ITrustedDeviceManager trustedDeviceManager;

  @Before
  public void setup() {
    context = ApplicationProvider.getApplicationContext();
    application = shadowOf(RuntimeEnvironment.getApplication());
    controller = Robolectric.buildService(TrustedDeviceUiDelegateService.class);

    service = controller.create().get();
    service.trustedDeviceManager = trustedDeviceManager;
    service.registerCallbacks();

    NotificationManager notificationManager =
        (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    shadowNotificationManager = shadowOf(notificationManager);

    KeyguardManager keyguardManager =
        (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
    shadowKeyguardManager = shadowOf(keyguardManager);
  }

  @Test
  public void onTrustedDeviceEnrollmentNotificationRequest_notInitiatedOnDevice_showNotification()
      throws RemoteException {
    ArgumentCaptor<IOnTrustedDeviceEnrollmentNotificationCallback> captor =
        ArgumentCaptor.forClass(IOnTrustedDeviceEnrollmentNotificationCallback.class);
    verify(trustedDeviceManager)
        .registerTrustedDeviceEnrollmentNotificationCallback(captor.capture());
    IOnTrustedDeviceEnrollmentNotificationCallback callback = captor.getValue();

    callback.onTrustedDeviceEnrollmentNotificationRequest(/* initiatedOnDevice= */ false);

    verify(trustedDeviceManager, never()).processEnrollment(anyBoolean());
    assertThat(shadowNotificationManager.getAllNotifications()).hasSize(1);
  }

  @Test
  public void
      onTrustedDeviceEnrollmentNotificationRequest_initiatedOnDevice_skipNotification_deviceSecure()
          throws RemoteException {
    shadowKeyguardManager.setIsDeviceSecure(true);
    ArgumentCaptor<IOnTrustedDeviceEnrollmentNotificationCallback> captor =
        ArgumentCaptor.forClass(IOnTrustedDeviceEnrollmentNotificationCallback.class);
    verify(trustedDeviceManager)
        .registerTrustedDeviceEnrollmentNotificationCallback(captor.capture());
    IOnTrustedDeviceEnrollmentNotificationCallback callback = captor.getValue();

    callback.onTrustedDeviceEnrollmentNotificationRequest(/* initiatedOnDevice= */ true);

    verify(trustedDeviceManager).processEnrollment(true);
    assertThat(shadowNotificationManager.getAllNotifications()).isEmpty();
  }

  @Test
  public void
      onTrustedDeviceEnrollmentNotificationRequest_initiatedOnDevice_skipNotification_deviceNotSecure()
          throws RemoteException {
    shadowKeyguardManager.setIsDeviceSecure(false);
    ArgumentCaptor<IOnTrustedDeviceEnrollmentNotificationCallback> captor =
        ArgumentCaptor.forClass(IOnTrustedDeviceEnrollmentNotificationCallback.class);
    verify(trustedDeviceManager)
        .registerTrustedDeviceEnrollmentNotificationCallback(captor.capture());
    IOnTrustedDeviceEnrollmentNotificationCallback callback = captor.getValue();

    callback.onTrustedDeviceEnrollmentNotificationRequest(/* initiatedOnDevice= */ true);

    verify(trustedDeviceManager).processEnrollment(false);
    assertThat(shadowNotificationManager.getAllNotifications()).isEmpty();
  }

  @Test
  public void onTrustedDeviceEnrollmentNotificationCancellation() throws RemoteException {
    ArgumentCaptor<IOnTrustedDeviceEnrollmentNotificationCallback> captor =
        ArgumentCaptor.forClass(IOnTrustedDeviceEnrollmentNotificationCallback.class);
    verify(trustedDeviceManager)
        .registerTrustedDeviceEnrollmentNotificationCallback(captor.capture());
    IOnTrustedDeviceEnrollmentNotificationCallback callback = captor.getValue();
    // Trigger a notification.
    callback.onTrustedDeviceEnrollmentNotificationRequest(/* initiatedOnDevice= */ true);

    callback.onTrustedDeviceEnrollmentNotificationCancellation();

    assertThat(shadowNotificationManager.getAllNotifications()).isEmpty();
  }

  @Test
  public void onDestroy_unbindsFromService() {
    service.onDestroy();

    assertThat(application.getBoundServiceConnections()).isEmpty();
  }
}
