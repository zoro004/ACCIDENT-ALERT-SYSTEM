#include <Wire.h>

#include <Adafruit_Sensor.h>
#include <Adafruit_ADXL345_U.h>

#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>


// =====================================================
// GPIO CONFIGURATION
// =====================================================

#define SDA_PIN             21
#define SCL_PIN             22

#define CANCEL_BUTTON_PIN   4
#define BUZZER_PIN          25


// =====================================================
// ADXL345 CONFIGURATION
// =====================================================

Adafruit_ADXL345_Unified accel =
    Adafruit_ADXL345_Unified(12345);


// =====================================================
// BLE CONFIGURATION
// =====================================================

#define SERVICE_UUID \
    "12345678-1234-1234-1234-1234567890ab"

#define CHARACTERISTIC_UUID \
    "abcdefab-1234-1234-1234-1234567890ab"


BLECharacteristic *pCharacteristic;

bool deviceConnected = false;


// =====================================================
// ACCIDENT STATE
// =====================================================

bool accidentActive = false;
bool sosConfirmed = false;


// =====================================================
// FRONT-DOWN DETECTION
//
// Your measured front-down values:
//
// X = -8.43 to -8.63
// Y =  0.47 to  0.78
// Z =  7.57 to  8.24
//
// Detection:
//
// X < -7.0
// |Y| < 2.0
// Z > 6.0
// =====================================================

#define FRONT_DOWN_X_THRESHOLD   -7.0
#define FRONT_DOWN_Y_LIMIT        2.0
#define FRONT_DOWN_Z_THRESHOLD    6.0


// Condition must remain true for this amount
// of time before accident sequence starts.
#define DETECTION_TIME_MS         300


// =====================================================
// BLE SERVER CALLBACKS
// =====================================================

class MyServerCallbacks : public BLEServerCallbacks {

  void onConnect(BLEServer *pServer) {

    deviceConnected = true;

    Serial.println();
    Serial.println("BLE Device Connected");
  }


  void onDisconnect(BLEServer *pServer) {

    deviceConnected = false;

    Serial.println();
    Serial.println("BLE Device Disconnected");

    pServer->getAdvertising()->start();

    Serial.println("BLE Advertising Restarted");
  }
};


// =====================================================
// SEND BLE MESSAGE
// =====================================================

void sendBleMessage(const char *message) {

  if (!deviceConnected) {

    Serial.println(
        "Phone is not connected."
    );

    return;
  }


  pCharacteristic->setValue(
      message
  );

  pCharacteristic->notify();


  Serial.print(
      "BLE Notification Sent: "
  );

  Serial.println(
      message
  );
}


// =====================================================
// CHECK FRONT-DOWN POSITION
// =====================================================

bool isFrontDown(
    float x,
    float y,
    float z
) {

  bool xCondition =
      x < FRONT_DOWN_X_THRESHOLD;


  bool yCondition =
      abs(y) < FRONT_DOWN_Y_LIMIT;


  bool zCondition =
      z > FRONT_DOWN_Z_THRESHOLD;


  return (
      xCondition &&
      yCondition &&
      zCondition
  );
}


// =====================================================
// START ACCIDENT SEQUENCE
// =====================================================

void startAccidentSequence() {

  if (accidentActive) {

    return;
  }


  accidentActive = true;

  sosConfirmed = false;


  Serial.println();
  Serial.println(
      "================================"
  );

  Serial.println(
      "ACCIDENT DETECTED!"
  );

  Serial.println(
      "FRONT-DOWN POSITION DETECTED"
  );

  Serial.println(
      "Driver response required."
  );

  Serial.println(
      "Press CANCEL button within 5 seconds."
  );


  // Turn buzzer ON

  digitalWrite(
      BUZZER_PIN,
      HIGH
  );


  // =================================================
  // 5 SECOND DRIVER RESPONSE WINDOW
  // =================================================

  for (
      int countdown = 5;
      countdown >= 1;
      countdown--
  ) {

    Serial.print(
        "Countdown: "
    );

    Serial.println(
        countdown
    );


    // -----------------------------------------------
    // Check cancel button
    // -----------------------------------------------

    if (
        digitalRead(
            CANCEL_BUTTON_PIN
        ) == LOW
    ) {

      Serial.println();

      Serial.println(
          "DRIVER RESPONSE DETECTED"
      );

      Serial.println(
          "SOS CANCELLED"
      );


      // Turn buzzer OFF

      digitalWrite(
          BUZZER_PIN,
          LOW
      );


      accidentActive = false;

      sosConfirmed = false;


      delay(500);


      Serial.println(
          "System returned to normal."
      );


      return;
    }


    delay(1000);
  }


  // =================================================
  // NO DRIVER RESPONSE
  // =================================================

  Serial.println();

  Serial.println(
      "NO DRIVER RESPONSE"
  );

  Serial.println(
      "SOS CONFIRMED"
  );


  sosConfirmed = true;


  // Keep buzzer ON

  digitalWrite(
      BUZZER_PIN,
      HIGH
  );


  // =================================================
  // SEND BLE ALERT
  // =================================================

  sendBleMessage(
      "ACCIDENT_DETECTED"
  );


  Serial.println(
      "Emergency alert sent to Flutter."
  );

  Serial.println(
      "Flutter should now send SOS SMS."
  );


  Serial.println(
      "================================"
  );
}


// =====================================================
// SETUP
// =====================================================

void setup() {

  Serial.begin(115200);

  delay(1000);


  Serial.println();
  Serial.println(
      "================================"
  );

  Serial.println(
      "ESP32 SOS ACCIDENT DETECTION"
  );

  Serial.println(
      "================================"
  );


  // =================================================
  // GPIO
  // =================================================

  pinMode(
      CANCEL_BUTTON_PIN,
      INPUT_PULLUP
  );


  pinMode(
      BUZZER_PIN,
      OUTPUT
  );


  digitalWrite(
      BUZZER_PIN,
      LOW
  );


  // =================================================
  // I2C
  // =================================================

  Wire.begin(
      SDA_PIN,
      SCL_PIN
  );


  Serial.println(
      "I2C initialized."
  );


  // =================================================
  // ADXL345
  // =================================================

  if (!accel.begin()) {

    Serial.println();
    Serial.println(
        "ERROR: ADXL345 NOT FOUND!"
    );

    Serial.println(
        "Check:"
    );

    Serial.println(
        "SDA -> GPIO 21"
    );

    Serial.println(
        "SCL -> GPIO 22"
    );

    Serial.println(
        "VCC -> 3.3V"
    );

    Serial.println(
        "GND -> GND"
    );


    while (true) {

      delay(1000);
    }
  }


  Serial.println(
      "ADXL345 detected!"
  );


  // Use +/-16G range

  accel.setRange(
      ADXL345_RANGE_16_G
  );


  Serial.println(
      "ADXL345 Range: +/-16G"
  );


  // =================================================
  // BLE
  // =================================================

  BLEDevice::init(
      "SOS_ESP32"
  );


  BLEServer *pServer =
      BLEDevice::createServer();


  pServer->setCallbacks(
      new MyServerCallbacks()
  );


  BLEService *pService =
      pServer->createService(
          SERVICE_UUID
      );


  pCharacteristic =
      pService->createCharacteristic(

          CHARACTERISTIC_UUID,

          BLECharacteristic::PROPERTY_READ |
          BLECharacteristic::PROPERTY_WRITE |
          BLECharacteristic::PROPERTY_NOTIFY
      );


  pCharacteristic->addDescriptor(
      new BLE2902()
  );


  pCharacteristic->setValue(
      "NORMAL"
  );


  pService->start();


  // =================================================
  // BLE ADVERTISING
  // =================================================

  BLEAdvertising *pAdvertising =
      BLEDevice::getAdvertising();


  pAdvertising->addServiceUUID(
      SERVICE_UUID
  );


  pAdvertising->setScanResponse(
      true
  );


  BLEDevice::startAdvertising();


  Serial.println();
  Serial.println(
      "BLE Advertising Started"
  );

  Serial.println(
      "Device: SOS_ESP32"
  );

  Serial.println(
      "Waiting for phone..."
  );


  Serial.println();
  Serial.println(
      "System ready."
  );

  Serial.println(
      "================================"
  );
}


// =====================================================
// LOOP
// =====================================================

void loop() {

  // =================================================
  // READ ADXL345
  // =================================================

  sensors_event_t event;

  accel.getEvent(
      &event
  );


  float x =
      event.acceleration.x;

  float y =
      event.acceleration.y;

  float z =
      event.acceleration.z;


  // =================================================
  // PRINT SENSOR VALUES
  // =================================================

  Serial.print(
      "X: "
  );

  Serial.print(
      x,
      2
  );

  Serial.print(
      " | Y: "
  );

  Serial.print(
      y,
      2
  );

  Serial.print(
      " | Z: "
  );

  Serial.println(
      z,
      2
  );


  // =================================================
  // FRONT-DOWN DETECTION
  // =================================================

  static unsigned long
      frontDownStartTime = 0;


  bool frontDown =
      isFrontDown(
          x,
          y,
          z
      );


  if (
      frontDown &&
      !accidentActive
  ) {

    // First detection

    if (
        frontDownStartTime == 0
    ) {

      frontDownStartTime =
          millis();

      Serial.println(
          "Possible front-down detected..."
      );
    }


    // Check whether condition
    // remained true for 300 ms

    if (
        millis() -
        frontDownStartTime
        >= DETECTION_TIME_MS
    ) {

      Serial.println(
          "Front-down condition confirmed."
      );


      startAccidentSequence();


      // Reset timer

      frontDownStartTime = 0;
    }

  } else {

    // Condition disappeared

    frontDownStartTime = 0;
  }


  // =================================================
  // KEEP BUZZER ON AFTER SOS
  // =================================================

  if (sosConfirmed) {

    digitalWrite(
        BUZZER_PIN,
        HIGH
    );
  }


  delay(50);
}