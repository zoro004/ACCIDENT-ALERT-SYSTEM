import 'package:flutter/services.dart';

class SmsService {
  static const MethodChannel _channel =
      MethodChannel('sos_sms');

  Future<String> sendSms({
    required String phone,
    required String message,
  }) async {

    try {

      final result =
          await _channel.invokeMethod<String>(
        'sendSms',
        {
          'phone': phone,
          'message': message,
        },
      );

      return result ?? 'SMS sent';

    } on PlatformException catch (e) {

      throw Exception(
        e.message ??
            'SMS sending failed',
      );
    }
  }
}