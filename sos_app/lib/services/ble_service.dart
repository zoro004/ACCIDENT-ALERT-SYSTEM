import 'dart:async';

import 'package:flutter_blue_plus/flutter_blue_plus.dart';

import '../utils/app_constants.dart';

class BleService {
  BluetoothDevice? connectedDevice;

  BluetoothCharacteristic? sosCharacteristic;

  final StreamController<String> _messageController =
      StreamController<String>.broadcast();

  Stream<String> get messageStream =>
      _messageController.stream;

  StreamSubscription<List<int>>? notificationSubscription;

  Future<List<ScanResult>> scan() async {
    final List<ScanResult> results = [];

    await FlutterBluePlus.stopScan();

    final completer =
        Completer<List<ScanResult>>();

    StreamSubscription<List<ScanResult>>?
        scanSubscription;

    scanSubscription =
        FlutterBluePlus.scanResults.listen(
      (scanResults) {

        results.clear();
        results.addAll(scanResults);

        for (final result in scanResults) {

          print(
            'Found BLE device: '
            '${result.device.platformName.isNotEmpty ? result.device.platformName : "Unknown"} '
            '${result.device.remoteId}',
          );
        }
      },
    );

    try {

      await FlutterBluePlus.startScan(
        timeout: const Duration(seconds: 10),
        androidUsesFineLocation: true,
      );

      await Future.delayed(
        const Duration(seconds: 10),
      );

      await FlutterBluePlus.stopScan();

      if (!completer.isCompleted) {
        completer.complete(results);
      }

    } catch (e) {

      if (!completer.isCompleted) {
        completer.completeError(e);
      }

    } finally {

      await scanSubscription.cancel();
    }

    return completer.future;
  }

  Future<void> connect(
    BluetoothDevice device,
  ) async {

    await device.connect(
      license: License.free,
      timeout: const Duration(seconds: 20),
      autoConnect: false,
    );

    connectedDevice = device;

    await Future.delayed(
      const Duration(seconds: 1),
    );

    final services =
        await device.discoverServices();

    print(
      'Found ${services.length} BLE services',
    );

    for (final service in services) {

      print(
        'Service: ${service.uuid}',
      );

      if (service.uuid
              .toString()
              .toLowerCase() ==
          AppConstants.serviceUuid
              .toLowerCase()) {

        for (final characteristic
            in service.characteristics) {

          print(
            'Characteristic: '
            '${characteristic.uuid}',
          );

          if (characteristic.uuid
                  .toString()
                  .toLowerCase() ==
              AppConstants.characteristicUuid
                  .toLowerCase()) {

            sosCharacteristic =
                characteristic;

            await characteristic
                .setNotifyValue(true);

            notificationSubscription =
                characteristic
                    .lastValueStream
                    .listen(
              (value) {

                if (value.isEmpty) {
                  return;
                }

                final message =
                    String.fromCharCodes(
                  value,
                );

                print(
                  'BLE MESSAGE: $message',
                );

                _messageController
                    .add(message);
              },
            );

            print(
              'SOS characteristic connected',
            );
          }
        }
      }
    }

    if (sosCharacteristic == null) {

      throw Exception(
        'SOS characteristic not found',
      );
    }
  }

  Future<void> disconnect() async {

    await notificationSubscription
        ?.cancel();

    notificationSubscription = null;

    if (connectedDevice != null) {
      await connectedDevice!.disconnect();
    }

    connectedDevice = null;
    sosCharacteristic = null;
  }

  void dispose() {

    notificationSubscription?.cancel();

    _messageController.close();
  }
}