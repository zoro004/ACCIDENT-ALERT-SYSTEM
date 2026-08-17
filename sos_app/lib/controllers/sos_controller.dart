import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:get/get.dart';

import '../models/emergency_contact_model.dart';
import '../services/ble_service.dart';
import '../services/contact_storage_service.dart';
import '../services/sms_service.dart';

class SosController extends GetxController {
  final BleService bleService;

  final SmsService smsService = SmsService();

  final ContactStorageService contactStorageService =
      ContactStorageService();

  SosController({
    required this.bleService,
  });

  // =========================================================
  // EXISTING SOS STATE
  // =========================================================

  final RxList<EmergencyContact> contacts =
      <EmergencyContact>[].obs;

  final RxString status =
      'Waiting for ESP32'.obs;

  final RxString lastBleMessage =
      ''.obs;

  final RxBool accidentDetected =
      false.obs;

  final RxBool sendingSms =
      false.obs;

  // =========================================================
  // BACKGROUND SOS SERVICE STATE
  // =========================================================

  final RxBool sosProtectionActive =
      false.obs;

  final RxBool backgroundEsp32Connected =
      false.obs;

  final RxString backgroundBleStatus =
      'SOS Protection is OFF'.obs;

  static const MethodChannel _methodChannel =
      MethodChannel('sos_sms');

  static const EventChannel _eventChannel =
      EventChannel('sos_status');

  StreamSubscription<String>?
      messageSubscription;

  StreamSubscription<dynamic>?
      serviceStatusSubscription;

  // =========================================================
  // INIT
  // =========================================================

  @override
  void onInit() {
    super.onInit();

    loadContacts();

    // Existing Flutter BLE message stream
    messageSubscription =
        bleService.messageStream.listen(
      handleBleMessage,
    );

    // Background Kotlin service status
    serviceStatusSubscription =
        _eventChannel
            .receiveBroadcastStream()
            .listen(
      _handleBackgroundServiceStatus,
      onError: (error) {
        debugPrint(
          'SOS service status error: $error',
        );
      },
    );
  }

  // =========================================================
  // BACKGROUND SERVICE STATUS
  // =========================================================

  void _handleBackgroundServiceStatus(
    dynamic event,
  ) {
    final message = event.toString();

    debugPrint(
      'Background SOS status: $message',
    );

    switch (message) {
      case 'SERVICE_STARTED':
        sosProtectionActive.value = true;
        backgroundBleStatus.value =
            'Searching for SOS ESP32...';
        break;

      case 'SEARCHING':
        sosProtectionActive.value = true;
        backgroundEsp32Connected.value = false;
        backgroundBleStatus.value =
            'Searching for SOS ESP32...';
        break;

      case 'CONNECTING':
        sosProtectionActive.value = true;
        backgroundEsp32Connected.value = false;
        backgroundBleStatus.value =
            'Connecting to SOS ESP32...';
        break;

      case 'CONNECTED':
        sosProtectionActive.value = true;
        backgroundEsp32Connected.value = true;
        backgroundBleStatus.value =
            'SOS ESP32 connected';
        break;

      case 'DISCONNECTED':
        sosProtectionActive.value = true;
        backgroundEsp32Connected.value = false;
        backgroundBleStatus.value =
            'ESP32 disconnected. Searching...';
        break;

      case 'STOPPED':
        sosProtectionActive.value = false;
        backgroundEsp32Connected.value = false;
        backgroundBleStatus.value =
            'SOS Protection is OFF';
        break;

      case 'BLUETOOTH_DISABLED':
        sosProtectionActive.value = true;
        backgroundEsp32Connected.value = false;
        backgroundBleStatus.value =
            'Bluetooth is disabled';
        break;

      default:
        backgroundBleStatus.value =
            message;
    }
  }

  // =========================================================
  // START SOS PROTECTION
  // =========================================================

  Future<void> startSosProtection() async {
    if (sosProtectionActive.value) {
      return;
    }

    try {
      final result =
          await _methodChannel.invokeMethod(
        'startBleService',
      );

      debugPrint(
        'BLE SERVICE RESULT: $result',
      );

      sosProtectionActive.value = true;

      backgroundBleStatus.value =
          'Starting SOS Protection...';

      Get.snackbar(
        'SOS Protection',
        'SOS Protection started',
        snackPosition:
            SnackPosition.BOTTOM,
      );
    } catch (e) {
      debugPrint(
        'BLE SERVICE ERROR: $e',
      );

      sosProtectionActive.value = false;

      Get.snackbar(
        'SOS Service Error',
        e.toString(),
        snackPosition:
            SnackPosition.BOTTOM,
      );
    }
  }

  // =========================================================
  // STOP SOS PROTECTION
  // =========================================================

  Future<void> stopSosProtection() async {
    if (!sosProtectionActive.value) {
      return;
    }

    try {
      final result =
          await _methodChannel.invokeMethod(
        'stopBleService',
      );

      debugPrint(
        'BLE SERVICE STOP RESULT: $result',
      );

      sosProtectionActive.value = false;
      backgroundEsp32Connected.value =
          false;

      backgroundBleStatus.value =
          'SOS Protection is OFF';

      Get.snackbar(
        'SOS Protection',
        'SOS Protection stopped',
        snackPosition:
            SnackPosition.BOTTOM,
      );
    } catch (e) {
      debugPrint(
        'BLE SERVICE STOP ERROR: $e',
      );

      Get.snackbar(
        'SOS Service Error',
        e.toString(),
        snackPosition:
            SnackPosition.BOTTOM,
      );
    }
  }

  // =========================================================
  // CONTACTS
  // =========================================================

  Future<void> loadContacts() async {
    final savedContacts =
        await contactStorageService
            .getContacts();

    contacts.assignAll(
      savedContacts,
    );
  }

  Future<void> addContact({
    required String name,
    required String phone,
  }) async {
    final cleanName =
        name.trim();

    final cleanPhone =
        phone.trim();

    if (cleanName.isEmpty) {
      Get.snackbar(
        'Invalid Contact',
        'Enter a contact name',
      );
      return;
    }

    if (cleanPhone.isEmpty) {
      Get.snackbar(
        'Invalid Number',
        'Enter a phone number',
      );
      return;
    }

    final exists = contacts.any(
      (contact) =>
          contact.phone == cleanPhone,
    );

    if (exists) {
      Get.snackbar(
        'Already Added',
        'This number is already an emergency contact',
      );
      return;
    }

    contacts.add(
      EmergencyContact(
        name: cleanName,
        phone: cleanPhone,
      ),
    );

    await contactStorageService
        .saveContacts(
      contacts.toList(),
    );

    Get.back();

    Get.snackbar(
      'Contact Added',
      '$cleanName added as emergency contact',
    );
  }

  Future<void> deleteContact(
    int index,
  ) async {
    if (index < 0 ||
        index >= contacts.length) {
      return;
    }

    contacts.removeAt(index);

    await contactStorageService
        .saveContacts(
      contacts.toList(),
    );
  }

  // =========================================================
  // EXISTING BLE MESSAGE
  // =========================================================

  Future<void> handleBleMessage(
    String message,
  ) async {
    debugPrint(
      'SOS Controller received: $message',
    );

    lastBleMessage.value =
        message;

    status.value =
        message;

    if (message ==
        'ACCIDENT_DETECTED') {
      await handleAccident();
    }
  }

  // =========================================================
  // ACCIDENT
  // =========================================================

  Future<void> handleAccident() async {
    if (accidentDetected.value) {
      return;
    }

    accidentDetected.value =
        true;

    status.value =
        'ACCIDENT DETECTED';

    if (contacts.isEmpty) {
      Get.snackbar(
        'SOS Failed',
        'No emergency contacts added',
        duration:
            const Duration(seconds: 5),
      );

      return;
    }

    await sendEmergencySms();
  }

  // =========================================================
  // SMS
  // =========================================================

  Future<void> sendEmergencySms() async {
    if (sendingSms.value) {
      return;
    }

    sendingSms.value =
        true;

    const message =
        'SOS ALERT!\n\n'
        'An accident has been detected. '
        'Please contact the driver immediately.';

    int successCount = 0;

    for (final contact
        in contacts.toList()) {
      try {
        debugPrint(
          'Sending SOS SMS to '
          '${contact.name}: '
          '${contact.phone}',
        );

        final result =
            await smsService.sendSms(
          phone: contact.phone,
          message: message,
        );

        debugPrint(
          'SMS result: $result',
        );

        successCount++;
      } catch (e) {
        debugPrint(
          'SMS failed for '
          '${contact.phone}: $e',
        );
      }
    }

    sendingSms.value =
        false;

    if (successCount > 0) {
      status.value =
          'SOS SMS sent';

      Get.snackbar(
        'SOS SENT',
        'Emergency SMS sent to '
        '$successCount contact(s)',
        backgroundColor:
            Colors.green,
        colorText:
            Colors.white,
        duration:
            const Duration(seconds: 5),
      );
    } else {
      status.value =
          'SMS sending failed';

      Get.snackbar(
        'SOS SMS Failed',
        'Could not send the emergency SMS',
        duration:
            const Duration(seconds: 5),
      );
    }
  }

  // =========================================================
  // RESET
  // =========================================================

  void resetAccident() {
    accidentDetected.value =
        false;

    status.value =
        'Waiting for ESP32';
  }

  // =========================================================
  // CLOSE
  // =========================================================

  @override
  void onClose() {
    messageSubscription?.cancel();
    serviceStatusSubscription?.cancel();

    super.onClose();
  }
}