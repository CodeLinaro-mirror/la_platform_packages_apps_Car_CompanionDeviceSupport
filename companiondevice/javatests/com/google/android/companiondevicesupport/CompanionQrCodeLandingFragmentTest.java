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

package com.google.android.companiondevicesupport;

import static android.os.Looper.getMainLooper;
import static com.google.common.truth.Truth.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest.permission;
import android.app.Application;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup.MarginLayoutParams;
import android.widget.ImageView;
import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.google.android.connecteddevice.model.AssociatedDevice;
import com.google.android.connecteddevice.model.OobData;
import com.google.android.connecteddevice.model.StartAssociationResponse;
import com.google.android.connecteddevice.ui.AssociatedDeviceDetails;
import com.google.android.connecteddevice.ui.AssociatedDeviceViewModel;
import com.google.android.connecteddevice.ui.AssociatedDeviceViewModel.AssociationState;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;

@RunWith(AndroidJUnit4.class)
public final class CompanionQrCodeLandingFragmentTest {
  @Rule
  public final InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

  private AssociatedDeviceViewModel mockViewModel;
  private MutableLiveData<AssociationState> associationState;
  private MutableLiveData<Integer> bluetoothState;
  private MutableLiveData<String> pairingCode;
  private MutableLiveData<List<AssociatedDeviceDetails>> associatedDevicesDetails;
  private MutableLiveData<AssociatedDevice> removedDevice;
  private MutableLiveData<Boolean> isServiceConnected;
  private MutableLiveData<String> advertisedCarName;
  private MutableLiveData<StartAssociationResponse> associationResponse;
  private ActivityController<TestHostActivity> activityController;

  @Before
  public void setUp() {
    Application application = ApplicationProvider.getApplicationContext();
    shadowOf(application)
        .grantPermissions(
            permission.BLUETOOTH_SCAN,
            permission.BLUETOOTH_ADVERTISE,
            permission.BLUETOOTH_CONNECT,
            permission.ACCESS_FINE_LOCATION);
    BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
    if (adapter != null) {
      shadowOf(adapter).setEnabled(true);
    }

    mockViewModel = mock(AssociatedDeviceViewModel.class);
    associationState = new MutableLiveData<>(AssociationState.NONE);
    bluetoothState = new MutableLiveData<>(BluetoothAdapter.STATE_ON);
    pairingCode = new MutableLiveData<>(null);
    associatedDevicesDetails = new MutableLiveData<>(new ArrayList<>());
    removedDevice = new MutableLiveData<>(null);
    isServiceConnected = new MutableLiveData<>(false);
    advertisedCarName = new MutableLiveData<>("TestCar");
    associationResponse = new MutableLiveData<>(null);

    when(mockViewModel.getAssociationState()).thenReturn(associationState);
    when(mockViewModel.getBluetoothState()).thenReturn(bluetoothState);
    when(mockViewModel.getPairingCode()).thenReturn(pairingCode);
    when(mockViewModel.getAssociatedDevicesDetails()).thenReturn(associatedDevicesDetails);
    when(mockViewModel.getRemovedDevice()).thenReturn(removedDevice);
    when(mockViewModel.isServiceConnected()).thenReturn(isServiceConnected);
    when(mockViewModel.getAdvertisedCarName()).thenReturn(advertisedCarName);
    when(mockViewModel.getAssociationResponse()).thenReturn(associationResponse);

    TestHostActivity.testViewModelFactory =
        new ViewModelProvider.Factory() {
          @SuppressWarnings("unchecked")
          @Override
          public <T extends ViewModel> T create(Class<T> modelClass) {
            return (T) mockViewModel;
          }
        };
  }

  @After
  public void tearDown() {
    if (activityController != null) {
      activityController.destroy();
    }
    TestHostActivity.testViewModelFactory = null;
  }

  @Test
  public void onViewCreated_setupProfileStateNone_startsAssociation() {
    associationState.setValue(AssociationState.NONE);
    TestHostActivity activity = launchHostActivity();

    attachFragment(activity, /* isStartedForSuw= */ true, /* isStartedForSetupProfile= */ true);

    verify(mockViewModel).startAssociation();
  }

  @Test
  public void onViewCreated_setupProfileStateNull_startsAssociation() {
    when(mockViewModel.getAssociationState()).thenReturn(new MutableLiveData<>());
    TestHostActivity activity = launchHostActivity();

    attachFragment(activity, /* isStartedForSuw= */ true, /* isStartedForSetupProfile= */ true);

    verify(mockViewModel).startAssociation();
  }

  @Test
  public void onViewCreated_setupProfileStatePending_doesNotStartAssociation() {
    associationState.setValue(AssociationState.PENDING);
    TestHostActivity activity = launchHostActivity();

    attachFragment(activity, /* isStartedForSuw= */ true, /* isStartedForSetupProfile= */ true);

    verify(mockViewModel, never()).startAssociation();
  }

  @Test
  public void onViewCreated_setupProfileStateStarting_doesNotStartAssociation() {
    associationState.setValue(AssociationState.STARTING);
    TestHostActivity activity = launchHostActivity();

    attachFragment(activity, /* isStartedForSuw= */ true, /* isStartedForSetupProfile= */ true);

    verify(mockViewModel, never()).startAssociation();
  }

  @Test
  public void onViewCreated_setupProfileStateStarted_doesNotStartAssociation() {
    associationState.setValue(AssociationState.STARTED);
    TestHostActivity activity = launchHostActivity();

    attachFragment(activity, /* isStartedForSuw= */ true, /* isStartedForSetupProfile= */ true);

    verify(mockViewModel, never()).startAssociation();
  }

  @Test
  public void onViewCreated_nonSetupProfile_startsAssociationOnButtonClick() {
    TestHostActivity activity = launchHostActivity();

    attachFragment(activity, /* isStartedForSuw= */ false, /* isStartedForSetupProfile= */ false);

    verify(mockViewModel, never()).startAssociation();

    activity
        .getSupportFragmentManager()
        .findFragmentById(R.id.fragment_container)
        .getView()
        .findViewById(R.id.add_associated_device_button)
        .performClick();
    shadowOf(getMainLooper()).idle();

    verify(mockViewModel).startAssociation();
  }

  @Test
  public void associationResponse_landingLayout_showsQrCodeWithWhiteBackgroundAndVerticalMargin() {
    TestHostActivity activity = launchHostActivity();
    attachFragment(activity, /* isStartedForSuw= */ false, /* isStartedForSetupProfile= */ false);

    OobData oobData = new OobData(new byte[16], new byte[12], new byte[12]);
    associationResponse.setValue(new StartAssociationResponse(oobData, new byte[16], "TestCar"));
    shadowOf(getMainLooper()).idle();

    View fragmentView =
        activity.getSupportFragmentManager().findFragmentById(R.id.fragment_container).getView();
    ImageView qrCodeView = fragmentView.findViewById(R.id.qr_code);
    View instructionsView = fragmentView.findViewById(R.id.association_qr_code_instructions);
    View addButtonView = fragmentView.findViewById(R.id.add_button_and_divider);

    assertThat(qrCodeView.getVisibility()).isEqualTo(View.VISIBLE);
    assertThat(instructionsView.getVisibility()).isEqualTo(View.GONE);
    assertThat(addButtonView.getVisibility()).isEqualTo(View.GONE);

    MarginLayoutParams layoutParams = (MarginLayoutParams) qrCodeView.getLayoutParams();
    int expectedMargin =
        activity.getResources().getDimensionPixelSize(R.dimen.settings_content_margin);
    assertThat(layoutParams.topMargin).isEqualTo(expectedMargin);

    Bitmap qrBitmap = ((BitmapDrawable) qrCodeView.getDrawable()).getBitmap();
    assertThat(qrBitmap).isNotNull();
    assertThat(qrBitmap.getPixel(0, 0)).isEqualTo(Color.WHITE);
    assertThat(hasPixelWithColor(qrBitmap, Color.BLACK)).isTrue();
  }

  @Test
  public void
      associationResponse_suwSetupProfileLayout_showsQrCodeWithWhiteBackgroundAndVerticalMargin() {
    TestHostActivity activity = launchHostActivity();
    attachFragment(activity, /* isStartedForSuw= */ true, /* isStartedForSetupProfile= */ true);

    OobData oobData = new OobData(new byte[16], new byte[12], new byte[12]);
    associationResponse.setValue(new StartAssociationResponse(oobData, new byte[16], "TestCar"));
    shadowOf(getMainLooper()).idle();

    View fragmentView =
        activity.getSupportFragmentManager().findFragmentById(R.id.fragment_container).getView();
    ImageView qrCodeView = fragmentView.findViewById(R.id.qr_code);
    MarginLayoutParams layoutParams = (MarginLayoutParams) qrCodeView.getLayoutParams();
    int expectedMargin = activity.getResources().getDimensionPixelSize(R.dimen.suw_content_margin);
    assertThat(layoutParams.topMargin).isEqualTo(expectedMargin);

    Bitmap qrBitmap = ((BitmapDrawable) qrCodeView.getDrawable()).getBitmap();
    assertThat(qrBitmap).isNotNull();
    assertThat(qrBitmap.getPixel(0, 0)).isEqualTo(Color.WHITE);
    assertThat(hasPixelWithColor(qrBitmap, Color.BLACK)).isTrue();
  }

  private static boolean hasPixelWithColor(Bitmap bitmap, int color) {
    for (int x = 0; x < bitmap.getWidth(); x++) {
      for (int y = 0; y < bitmap.getHeight(); y++) {
        if (bitmap.getPixel(x, y) == color) {
          return true;
        }
      }
    }
    return false;
  }

  private TestHostActivity launchHostActivity() {
    Intent intent = new Intent(ApplicationProvider.getApplicationContext(), TestHostActivity.class);
    intent.putExtra("is_setup_profile_association", false);
    activityController = Robolectric.buildActivity(TestHostActivity.class, intent);
    TestHostActivity activity = activityController.setup().get();
    shadowOf(getMainLooper()).idle();
    return activity;
  }

  private void attachFragment(
      TestHostActivity activity, boolean isStartedForSuw, boolean isStartedForSetupProfile) {
    if (!isStartedForSuw) {
      activity.setTheme(R.style.Theme_CompanionDevice_Car_CarUi_WithToolbar);
    }
    CompanionQrCodeLandingFragment fragment =
        CompanionQrCodeLandingFragment.newInstance(isStartedForSuw, isStartedForSetupProfile);
    activity
        .getSupportFragmentManager()
        .beginTransaction()
        .replace(R.id.fragment_container, fragment)
        .commitNow();
    shadowOf(getMainLooper()).idle();
  }

  /** Subclass of {@link SetupWizardAssociationActivity} that injects a test ViewModel factory. */
  public static final class TestHostActivity extends SetupWizardAssociationActivity {
    static ViewModelProvider.Factory testViewModelFactory;

    @Override
    public void onCreate(Bundle savedInstanceState) {
      setTheme(R.style.Theme_CompanionDevice_Car_SetupWizard_NoActionBar);
      super.onCreate(savedInstanceState);
    }

    @Override
    ViewModelProvider.Factory createViewModelFactory() {
      return testViewModelFactory;
    }
  }
}
