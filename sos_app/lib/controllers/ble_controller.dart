import 'dart:io';

import 'package:flutter_blue_plus/flutter_blue_plus.dart';
import 'package:get/get.dart';
import 'package:permission_handler/permission_handler.dart';

import '../services/ble_service.dart';

class BleController extends GetxController {

  final BleService bleService =
      BleService();

  final RxList<ScanResult>
      scanResults =
      <ScanResult>[].obs;

  final RxBool isScanning =
      false.obs;

  final RxBool isConnected =
      false.obs;

  final RxBool bluetoothOn =
      false.obs;

  final RxString status =
      'Initializing Bluetooth...'.obs;

  final RxString lastMessage =
      ''.obs;

  @override
  void onInit() {

    super.onInit();

    initializeBluetooth();
  }

  Future<void> initializeBluetooth() async {
  status.value = 'Requesting Bluetooth permissions...';

  if (Platform.isAndroid) {
    final bluetoothScan =
        await Permission.bluetoothScan.request();

    final bluetoothConnect =
        await Permission.bluetoothConnect.request();

    final location =
        await Permission.location.request();

    print(
      'Bluetooth scan permission: $bluetoothScan',
    );

    print(
      'Bluetooth connect permission: $bluetoothConnect',
    );

    print(
      'Location permission: $location',
    );

    if (!bluetoothScan.isGranted ||
        !bluetoothConnect.isGranted ||
        !location.isGranted) {
      status.value =
          'Bluetooth/Location permission denied';

      return;
    }
  }

  try {
    final state =
        await FlutterBluePlus.adapterState.first;

    bluetoothOn.value =
        state == BluetoothAdapterState.on;

    if (bluetoothOn.value) {
      status.value = 'Bluetooth is ON';
    } else {
      status.value = 'Bluetooth is OFF';
    }
  } catch (e) {
    status.value =
        'Bluetooth error: $e';
  }

  FlutterBluePlus.adapterState.listen(
    (state) {
      bluetoothOn.value =
          state == BluetoothAdapterState.on;

      if (bluetoothOn.value) {
        status.value = 'Bluetooth is ON';
      } else {
        status.value = 'Bluetooth is OFF';
      }
    },
  );

  bleService.messageStream.listen(
    (message) {
      lastMessage.value = message;
    },
  );
}

  Future<void> scan() async {

    if (!bluetoothOn.value) {

      status.value =
          'Please turn Bluetooth ON';

      return;
    }

    isScanning.value = true;

    scanResults.clear();

    status.value =
        'Scanning for ESP32...';

    try {

      final results =
          await bleService.scan();

      scanResults.assignAll(
        results,
      );

      if (results.isEmpty) {

        status.value =
            'No BLE devices found';

      } else {

        status.value =
            'Found ${results.length} device(s)';
      }

    } catch (e) {

      status.value =
          'Scan error: $e';

    } finally {

      isScanning.value = false;
    }
  }

  Future<void> connect(
      BluetoothDevice device) async {

    status.value =
        'Connecting to ESP32...';

    try {

      await bleService.connect(
        device,
      );

      isConnected.value =
          true;

      status.value =
          'ESP32 connected';

    } catch (e) {

      isConnected.value =
          false;

      status.value =
          'Connection failed: $e';
    }
  }

  Future<void> disconnect() async {

    await bleService.disconnect();

    isConnected.value =
        false;

    status.value =
        'Disconnected';
  }

  @override
  void onClose() {

    bleService.dispose();

    super.onClose();
  }
}