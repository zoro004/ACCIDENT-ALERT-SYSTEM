import 'package:flutter/material.dart';
import 'package:flutter_blue_plus/flutter_blue_plus.dart';
import 'package:get/get.dart';

import '../controllers/ble_controller.dart';
import '../controllers/sos_controller.dart';

class HomeView extends StatelessWidget {
  HomeView({super.key});

  final BleController bleController =
      Get.put(BleController());

  late final SosController sosController =
      Get.put(
    SosController(
      bleService:
          bleController.bleService,
    ),
  );

  @override
  Widget build(
    BuildContext context,
  ) {
    final theme =
        Theme.of(context);

    return Scaffold(
      backgroundColor:
          theme.colorScheme.surface,

      appBar: AppBar(
        title: const Text(
          'SOS Emergency',
        ),
        centerTitle: false,

        actions: [
          IconButton(
            tooltip:
                'Emergency contacts',
            icon: const Icon(
              Icons.contacts_outlined,
            ),
            onPressed: () =>
                _showAddContactDialog(
              context,
            ),
          ),
          const SizedBox(width: 4),
        ],
      ),

      body: SafeArea(
        child: RefreshIndicator(
          onRefresh: () async {
            bleController.scan();
          },

          child: ListView(
            padding:
                const EdgeInsets.fromLTRB(
              16,
              12,
              16,
              24,
            ),

            children: [
              _buildSosProtectionCard(
                theme,
              ),

              const SizedBox(
                height: 16,
              ),

              // _buildConnectionCard(
              //   theme,
              // ),

              const SizedBox(
                height: 20,
              ),

              // _sectionLabel(
              //   'Connect Device',
              // ),

              const SizedBox(
                height: 8,
              ),

              // _buildScanButton(
              //   theme,
              // ),

              const SizedBox(
                height: 12,
              ),

              // _buildDeviceList(
              //   theme,
              // ),

              const SizedBox(
                height: 24,
              ),

              _buildContactsSection(
                theme,
              ),
            ],
          ),
        ),
      ),

      floatingActionButton:
          FloatingActionButton.extended(
        onPressed: () =>
            _showAddContactDialog(
          context,
        ),
        icon: const Icon(
          Icons.person_add_alt_1,
        ),
        label: const Text(
          'Add Contact',
        ),
      ),
    );
  }

  // =========================================================
  // SECTION LABEL
  // =========================================================

  Widget _sectionLabel(
    String text,
  ) {
    return Text(
      text.toUpperCase(),

      style: const TextStyle(
        fontSize: 12,
        fontWeight:
            FontWeight.w700,
        letterSpacing: 0.8,
        color: Colors.grey,
      ),
    );
  }

  // =========================================================
  // SOS PROTECTION CARD
  // =========================================================

  Widget _buildSosProtectionCard(
    ThemeData theme,
  ) {
    return Obx(() {
      final active =
          sosController
              .sosProtectionActive
              .value;

      final connected =
          sosController
              .backgroundEsp32Connected
              .value;

      final accident =
          sosController
              .accidentDetected
              .value;

      Color accentColor;

      if (accident) {
        accentColor =
            Colors.red;
      } else if (connected) {
        accentColor =
            Colors.green;
      } else if (active) {
        accentColor =
            Colors.orange;
      } else {
        accentColor =
            Colors.grey;
      }

      IconData icon;

      if (accident) {
        icon =
            Icons.warning_rounded;
      } else if (connected) {
        icon =
            Icons.shield_outlined;
      } else if (active) {
        icon =
            Icons.bluetooth_searching;
      } else {
        icon =
            Icons.shield_outlined;
      }

      String title;

      if (accident) {
        title =
            'ACCIDENT DETECTED';
      } else if (connected) {
        title =
            'SOS Protection Active';
      } else if (active) {
        title =
            'SOS Protection Active';
      } else {
        title =
            'SOS Protection Off';
      }

      return Container(
        decoration:
            BoxDecoration(
          borderRadius:
              BorderRadius.circular(
            20,
          ),

          color: accentColor
              .withOpacity(0.08),

          border:
              Border.all(
            color: accentColor
                .withOpacity(0.25),
          ),
        ),

        padding:
            const EdgeInsets.symmetric(
          vertical: 24,
          horizontal: 20,
        ),

        child: Column(
          children: [
            Icon(
              icon,
              size: 56,
              color: accentColor,
            ),

            const SizedBox(
              height: 12,
            ),

            Text(
              title,
              textAlign:
                  TextAlign.center,

              style: theme
                  .textTheme
                  .titleLarge
                  ?.copyWith(
                fontWeight:
                    FontWeight.bold,
                color:
                    accentColor,
              ),
            ),

            const SizedBox(
              height: 8,
            ),

            Text(
              sosController
                  .backgroundBleStatus
                  .value,

              textAlign:
                  TextAlign.center,

              style: theme
                  .textTheme
                  .bodyMedium
                  ?.copyWith(
                color:
                    Colors.grey[700],
              ),
            ),

            const SizedBox(
              height: 18,
            ),

            if (!active)

              SizedBox(
                width:
                    double.infinity,

                child:
                    FilledButton.icon(
                  onPressed:
                      sosController
                          .startSosProtection,

                  icon: const Icon(
                    Icons
                        .shield_moon_outlined,
                  ),

                  label: const Text(
                    'Start SOS Protection',
                  ),

                  style:
                      FilledButton.styleFrom(
                    padding:
                        const EdgeInsets
                            .symmetric(
                      vertical: 14,
                    ),
                  ),
                ),
              )

            else

              SizedBox(
                width:
                    double.infinity,

                child:
                    OutlinedButton.icon(
                  onPressed:
                      sosController
                          .stopSosProtection,

                  icon: const Icon(
                    Icons
                        .shield_outlined,
                  ),

                  label: const Text(
                    'Turn Off SOS Protection',
                  ),

                  style:
                      OutlinedButton.styleFrom(
                    foregroundColor:
                        Colors.red,

                    side:
                        const BorderSide(
                      color: Colors.red,
                    ),

                    padding:
                        const EdgeInsets
                            .symmetric(
                      vertical: 14,
                    ),
                  ),
                ),
              ),

            if (accident) ...[
              const SizedBox(
                height: 12,
              ),

              OutlinedButton.icon(
                onPressed:
                    sosController
                        .resetAccident,

                icon: const Icon(
                  Icons.refresh,
                  size: 18,
                ),

                label: const Text(
                  'Reset Test',
                ),
              ),
            ],
          ],
        ),
      );
    });
  }

  // =========================================================
  // ESP32 CONNECTION CARD
  // =========================================================

  // Widget _buildConnectionCard(
  //   ThemeData theme,
  // ) {
  //   return Obx(() {
  //     final protectionActive =
  //         sosController
  //             .sosProtectionActive
  //             .value;

  //     final connected =
  //         sosController
  //             .backgroundEsp32Connected
  //             .value;

  //     Color color;

  //     IconData icon;

  //     String title;

  //     String subtitle;

  //     if (!protectionActive) {
  //       color = Colors.grey;

  //       icon =
  //           Icons.bluetooth_disabled;

  //       title =
  //           'ESP32 Not Connected';

  //       subtitle =
  //           'SOS Protection is OFF';
  //     } else if (connected) {
  //       color = Colors.green;

  //       icon =
  //           Icons.bluetooth_connected;

  //       title =
  //           'ESP32 Connected';

  //       subtitle =
  //           'SOS monitoring is active';
  //     } else {
  //       color = Colors.orange;

  //       icon =
  //           Icons.bluetooth_searching;

  //       title =
  //           'ESP32 Not Connected';

  //       subtitle =
  //           sosController
  //               .backgroundBleStatus
  //               .value;
  //     }

  //     return Card(
  //       elevation: 0,

  //       color: theme
  //           .colorScheme
  //           .surfaceContainerHighest
  //           .withOpacity(0.4),

  //       shape:
  //           RoundedRectangleBorder(
  //         borderRadius:
  //             BorderRadius.circular(
  //           16,
  //         ),
  //       ),

  //       child: Padding(
  //         padding:
  //             const EdgeInsets.symmetric(
  //           horizontal: 16,
  //           vertical: 14,
  //         ),

  //         child: Row(
  //           children: [
  //             Icon(
  //               icon,
  //               color: color,
  //               size: 30,
  //             ),

  //             const SizedBox(
  //               width: 14,
  //             ),

  //             Expanded(
  //               child: Column(
  //                 crossAxisAlignment:
  //                     CrossAxisAlignment
  //                         .start,

  //                 children: [
  //                   Text(
  //                     title,

  //                     style: theme
  //                         .textTheme
  //                         .titleSmall
  //                         ?.copyWith(
  //                       fontWeight:
  //                           FontWeight.w600,
  //                     ),
  //                   ),

  //                   const SizedBox(
  //                     height: 3,
  //                   ),

  //                   Text(
  //                     subtitle,

  //                     style: theme
  //                         .textTheme
  //                         .bodySmall
  //                         ?.copyWith(
  //                       color:
  //                           Colors.grey[600],
  //                     ),
  //                   ),
  //                 ],
  //               ),
  //             ),

  //             if (protectionActive &&
  //                 connected)
  //               const Icon(
  //                 Icons.check_circle,
  //                 color: Colors.green,
  //                 size: 22,
  //               ),
  //           ],
  //         ),
  //       ),
  //     );
  //   });
  // }

  // =========================================================
  // SCAN BUTTON
  // =========================================================

  // Widget _buildScanButton(
  //   ThemeData theme,
  // ) {
  //   return Obx(
  //     () => FilledButton.tonalIcon(
  //       onPressed:
  //           bleController
  //                   .isScanning
  //                   .value
  //               ? null
  //               : bleController.scan,

  //       icon:
  //           bleController
  //                   .isScanning
  //                   .value
  //               ? const SizedBox(
  //                   height: 16,
  //                   width: 16,
  //                   child:
  //                       CircularProgressIndicator(
  //                     strokeWidth: 2,
  //                   ),
  //                 )
  //               : const Icon(
  //                   Icons
  //                       .bluetooth_searching,
  //                 ),

  //       label: Text(
  //         bleController
  //                 .isScanning
  //                 .value
  //             ? 'Scanning…'
  //             : 'Scan for ESP32',
  //       ),

  //       style:
  //           FilledButton.styleFrom(
  //         padding:
  //             const EdgeInsets.symmetric(
  //           vertical: 14,
  //         ),

  //         shape:
  //             RoundedRectangleBorder(
  //           borderRadius:
  //               BorderRadius.circular(
  //             14,
  //           ),
  //         ),
  //       ),
  //     ),
  //   );
  // }

  // // =========================================================
  // // DEVICE LIST
  // // =========================================================

  // Widget _buildDeviceList(
  //   ThemeData theme,
  // ) {
  //   return Obx(() {
  //     if (bleController
  //         .scanResults
  //         .isEmpty) {
  //       return const SizedBox
  //           .shrink();
  //     }

  //     return Column(
  //       crossAxisAlignment:
  //           CrossAxisAlignment
  //               .start,

  //       children: [
  //         _sectionLabel(
  //           'Available Devices',
  //         ),

  //         const SizedBox(
  //           height: 8,
  //         ),

  //         ...bleController
  //             .scanResults
  //             .map(
  //           (result) {
  //             final device =
  //                 result.device;

  //             final name =
  //                 device
  //                         .platformName
  //                         .isNotEmpty
  //                     ? device
  //                         .platformName
  //                     : 'Unknown Device';

  //             return Card(
  //               elevation: 0,

  //               margin:
  //                   const EdgeInsets
  //                       .only(
  //                 bottom: 8,
  //               ),

  //               shape:
  //                   RoundedRectangleBorder(
  //                 borderRadius:
  //                     BorderRadius
  //                         .circular(
  //                   14,
  //                 ),

  //                 side:
  //                     BorderSide(
  //                   color: Colors
  //                       .grey
  //                       .withOpacity(
  //                     0.2,
  //                   ),
  //                 ),
  //               ),

  //               child: ListTile(
  //                 shape:
  //                     RoundedRectangleBorder(
  //                   borderRadius:
  //                       BorderRadius
  //                           .circular(
  //                     14,
  //                   ),
  //                 ),

  //                 leading:
  //                     const CircleAvatar(
  //                   child: Icon(
  //                     Icons.bluetooth,
  //                     size: 20,
  //                   ),
  //                 ),

  //                 title: Text(
  //                   name,
  //                   style:
  //                       const TextStyle(
  //                     fontWeight:
  //                         FontWeight
  //                             .w600,
  //                   ),
  //                 ),

  //                 subtitle:
  //                     Text(
  //                   device.remoteId
  //                       .toString(),
  //                 ),

  //                 trailing:
  //                     Text(
  //                   '${result.rssi} dBm',
  //                   style: theme
  //                       .textTheme
  //                       .bodySmall,
  //                 ),

  //                 onTap: () =>
  //                     bleController
  //                         .connect(
  //                   device,
  //                 ),
  //               ),
  //             );
  //           },
  //         ),
  //       ],
  //     );
  //   });
  // }

  // =========================================================
  // CONTACTS
  // =========================================================

  Widget _buildContactsSection(
    ThemeData theme,
  ) {
    return Obx(() {
      return Card(
        elevation: 0,

        color: theme
            .colorScheme
            .surfaceContainerHighest
            .withOpacity(0.4),

        shape:
            RoundedRectangleBorder(
          borderRadius:
              BorderRadius.circular(
            18,
          ),
        ),

        child: Padding(
          padding:
              const EdgeInsets.fromLTRB(
            16,
            14,
            8,
            8,
          ),

          child: Column(
            crossAxisAlignment:
                CrossAxisAlignment
                    .start,

            children: [
              Row(
                mainAxisAlignment:
                    MainAxisAlignment
                        .spaceBetween,

                children: [
                  Text(
                    'Emergency Contacts',

                    style: theme
                        .textTheme
                        .titleMedium
                        ?.copyWith(
                      fontWeight:
                          FontWeight.bold,
                    ),
                  ),

                  IconButton(
                    onPressed: () =>
                        _showAddContactDialog(
                      Get.context!,
                    ),

                    icon:
                        const Icon(
                      Icons
                          .add_circle_outline,
                    ),
                  ),
                ],
              ),

              const Divider(
                height: 1,
              ),

              if (sosController
                  .contacts
                  .isEmpty)
                const Padding(
                  padding:
                      EdgeInsets.symmetric(
                    vertical: 24,
                  ),

                  child: Center(
                    child: Text(
                      'No emergency contacts added yet',
                      style:
                          TextStyle(
                        color:
                            Colors.grey,
                      ),
                    ),
                  ),
                )
              else
                ...List.generate(
                  sosController
                      .contacts
                      .length,

                  (index) {
                    final contact =
                        sosController
                            .contacts[index];

                    return ListTile(
                      contentPadding:
                          EdgeInsets.zero,

                      leading:
                          const CircleAvatar(
                        child:
                            Icon(
                          Icons.person,
                          size: 20,
                        ),
                      ),

                      title: Text(
                        contact.name,
                        style:
                            const TextStyle(
                          fontWeight:
                              FontWeight
                                  .w600,
                        ),
                      ),

                      subtitle:
                          Text(
                        contact.phone,
                      ),

                      trailing:
                          IconButton(
                        icon:
                            const Icon(
                          Icons
                              .delete_outline,
                          color:
                              Colors.red,
                        ),

                        onPressed: () =>
                            sosController
                                .deleteContact(
                          index,
                        ),
                      ),
                    );
                  },
                ),
            ],
          ),
        ),
      );
    });
  }

  // =========================================================
  // ADD CONTACT
  // =========================================================

  void _showAddContactDialog(
    BuildContext context,
  ) {
    final nameController =
        TextEditingController();

    final phoneController =
        TextEditingController();

    Get.dialog(
      AlertDialog(
        shape:
            RoundedRectangleBorder(
          borderRadius:
              BorderRadius.circular(
            18,
          ),
        ),

        title: const Text(
          'Add Emergency Contact',
        ),

        content: Column(
          mainAxisSize:
              MainAxisSize.min,

          children: [
            TextField(
              controller:
                  nameController,

              textInputAction:
                  TextInputAction.next,

              decoration:
                  const InputDecoration(
                labelText:
                    'Contact Name',
                prefixIcon:
                    Icon(
                  Icons.person_outline,
                ),
                border:
                    OutlineInputBorder(
                  borderRadius:
                      BorderRadius.all(
                    Radius.circular(
                      12,
                    ),
                  ),
                ),
              ),
            ),

            const SizedBox(
              height: 14,
            ),

            TextField(
              controller:
                  phoneController,

              keyboardType:
                  TextInputType.phone,

              decoration:
                  const InputDecoration(
                labelText:
                    'Phone Number',
                hintText:
                    '+91XXXXXXXXXX',
                prefixIcon:
                    Icon(
                  Icons.phone_outlined,
                ),
                border:
                    OutlineInputBorder(
                  borderRadius:
                      BorderRadius.all(
                    Radius.circular(
                      12,
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),

        actions: [
          TextButton(
            onPressed: () =>
                Get.back(),

            child:
                const Text(
              'Cancel',
            ),
          ),

          FilledButton(
            onPressed: () {
              sosController
                  .addContact(
                name:
                    nameController
                        .text,

                phone:
                    phoneController
                        .text,
              );
            },

            child:
                const Text(
              'Save',
            ),
          ),
        ],
      ),
    );
  }
}