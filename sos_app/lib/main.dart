import 'package:flutter/material.dart';
import 'package:get/get.dart';

import 'views/home_view.dart';

void main() {
  runApp(
    const SosApp(),
  );
}

class SosApp extends StatelessWidget {
  const SosApp({super.key});

  @override
  Widget build(BuildContext context) {

    return GetMaterialApp(
      debugShowCheckedModeBanner: false,

      title: 'SOS Emergency System',

      theme: ThemeData(
        colorScheme:
            ColorScheme.fromSeed(
          seedColor: Colors.red,
        ),

        useMaterial3: true,
      ),

      home: HomeView(),
    );
  }
}