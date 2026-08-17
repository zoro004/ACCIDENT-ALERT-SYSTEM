import 'dart:convert';

import 'package:shared_preferences/shared_preferences.dart';

import '../models/emergency_contact_model.dart';

class ContactStorageService {
  static const String _key = 'emergency_contacts';

  // Key that Kotlin will read
  static const String _kotlinKey =
      'emergency_contacts_json';

  Future<List<EmergencyContact>> getContacts() async {
    final prefs =
        await SharedPreferences.getInstance();

    final data =
        prefs.getStringList(_key) ?? [];

    return data.map((item) {
      return EmergencyContact.fromJson(
        jsonDecode(item),
      );
    }).toList();
  }

  Future<void> saveContacts(
    List<EmergencyContact> contacts,
  ) async {

    final prefs =
        await SharedPreferences.getInstance();

    // Existing Flutter format
    final data = contacts.map((contact) {
      return jsonEncode(
        contact.toJson(),
      );
    }).toList();

    await prefs.setStringList(
      _key,
      data,
    );

    // ------------------------------------------------
    // JSON STRING FOR KOTLIN
    // ------------------------------------------------

    final kotlinData =
        contacts.map((contact) {
      return contact.toJson();
    }).toList();

    await prefs.setString(
      _kotlinKey,
      jsonEncode(kotlinData),
    );
  }
}