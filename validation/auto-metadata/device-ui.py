"""Compact read-only UI inventory for validation; never prints URL/password fields."""
import subprocess, xml.etree.ElementTree as ET
adb=r"C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe"
subprocess.run([adb,"shell","uiautomator","dump","/sdcard/radiodroid-metadata-ui.xml"],capture_output=True)
raw=subprocess.check_output([adb,"shell","cat","/sdcard/radiodroid-metadata-ui.xml"])
for node in ET.fromstring(raw).iter("node"):
 text=node.attrib.get("text") or node.attrib.get("content-desc")
 if text and node.attrib.get("password") != "true" and "://" not in text:
  print(text, node.attrib.get("bounds"), node.attrib.get("resource-id"))
