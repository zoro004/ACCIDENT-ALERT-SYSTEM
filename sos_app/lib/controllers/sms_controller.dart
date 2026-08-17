import 'package:get/get.dart';

import '../services/sms_service.dart';

class SmsController extends GetxController {

  final SmsService smsService =
      SmsService();

  final RxBool isSending =
      false.obs;

  Future<void> sendSms({
    required String phone,
    required String message,
  }) async {

    isSending.value = true;

    try {

      final result =
          await smsService.sendSms(
        phone: phone,
        message: message,
      );

      Get.snackbar(
        'SMS',
        result,
      );

    } catch (e) {

      Get.snackbar(
        'SMS Error',
        e.toString(),
      );

    } finally {

      isSending.value = false;
    }
  }
}