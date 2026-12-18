#!/usr/bin/env bash
set -e

echo "=== SCC VOTES — 5-Second Wireless ADB Setup ==="
echo "1. Checking USB-connected device..."
adb devices

USB_SERIAL=$(adb devices | awk 'NR>1 && $2=="device" && $1 !~ /:/ {print $1; exit}')
if [ -z "$USB_SERIAL" ]; then
  echo ""
  echo "No USB device detected yet!"
  echo "Make sure on your Xiaomi 15T:"
  echo "  - Developer options -> USB debugging is ON"
  echo "  - Developer options -> Install via USB is ON"
  echo "  - Plugged in via USB and tapped 'Allow' on the RSA popup"
  exit 1
fi

echo "Found USB device: $USB_SERIAL"
echo "2. Switching device to TCP/IP mode on port 5555..."
adb -s "$USB_SERIAL" tcpip 5555
sleep 2

# Auto-detect phone IP (if using phone hotspot, default gateway is the phone!)
PHONE_IP=$(ip route | awk '/default/ {print $3; exit}')
echo "Detected hotspot/gateway IP: $PHONE_IP"
read -rp "Press Enter to connect to $PHONE_IP:5555 (or type your phone's Wi-Fi IP): " CUSTOM_IP
TARGET_IP="${CUSTOM_IP:-$PHONE_IP}"

echo "3. Connecting wirelessly to $TARGET_IP:5555..."
adb connect "$TARGET_IP:5555"

echo ""
echo "Connected devices:"
adb devices
echo ""
echo "DONE! You can now UNPLUG your USB cable."
echo "Next, run:  ./dev-watch.sh"
