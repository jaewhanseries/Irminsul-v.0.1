from pathlib import Path
import xml.etree.ElementTree as ET

ANDROID = '{http://schemas.android.com/apk/res/android}'
ET.register_namespace('android', 'http://schemas.android.com/apk/res/android')
manifest = Path('android/app/src/main/AndroidManifest.xml')
tree = ET.parse(manifest)
root = tree.getroot()
activity = next((node for node in root.iter('activity')
                 if node.get(ANDROID + 'name', '').endswith('MainActivity')), None)
if activity is None:
    raise SystemExit('MainActivity not found in generated manifest')
activity.set(ANDROID + 'exported', 'true')

# Separate filters keep Android's MIME matching predictable for shared text and trace files.
def add_filter(action, mime, scheme=None):
    filt = ET.SubElement(activity, 'intent-filter')
    ET.SubElement(filt, 'action').set(ANDROID + 'name', action)
    ET.SubElement(filt, 'category').set(ANDROID + 'name', 'android.intent.category.DEFAULT')
    if action == 'android.intent.action.VIEW':
        ET.SubElement(filt, 'category').set(ANDROID + 'name', 'android.intent.category.BROWSABLE')
    data = ET.SubElement(filt, 'data')
    data.set(ANDROID + 'mimeType', mime)
    if scheme:
        data.set(ANDROID + 'scheme', scheme)

for mime in ('text/plain', 'application/octet-stream', 'application/zip',
             'application/gzip', 'application/json', '*/*'):
    add_filter('android.intent.action.SEND', mime)
add_filter('android.intent.action.VIEW', '*/*', 'content')
manifest.write_text('<?xml version="1.0" encoding="utf-8"?>\n' + ET.tostring(root, encoding='unicode'))

# Capacitor 6's generated launcher is MainActivity.java (not Kotlin). Register the
# Kotlin plugin there and forward warm-start intents through BridgeActivity.
main = Path('android/app/src/main/java/app/irminsul/companion/MainActivity.java')
main.parent.mkdir(parents=True, exist_ok=True)
main.write_text('''package app.irminsul.companion;

import android.content.Intent;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(IrminsulSharePlugin.class);
        registerPlugin(WirelessAdbPlugin.class);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        setIntent(intent);
        super.onNewIntent(intent);
    }
}
''')
plugin_source = Path('android-custom/app/src/main/java/app/irminsul/companion/IrminsulSharePlugin.kt')
plugin_dest = main.parent / 'IrminsulSharePlugin.kt'
plugin_dest.write_text(plugin_source.read_text())
adb_plugin_source = Path('android-custom/app/src/main/java/app/irminsul/companion/WirelessAdbPlugin.kt')
(main.parent / 'WirelessAdbPlugin.kt').write_text(adb_plugin_source.read_text())
for filename in ('WirelessAdbManager.kt', 'IrminsulPairingReplyReceiver.kt'):
    source = Path('android-custom/app/src/main/java/app/irminsul/companion') / filename
    (main.parent / filename).write_text(source.read_text())

# Manifest permissions and the non-exported RemoteInput receiver.
application = root.find('application')
if application is None:
    raise SystemExit('Application node missing from generated manifest')
permission_index = list(root).index(application)
for permission in ('android.permission.ACCESS_WIFI_STATE',
                   'android.permission.CHANGE_WIFI_MULTICAST_STATE',
                   'android.permission.NEARBY_WIFI_DEVICES',
                   'android.permission.POST_NOTIFICATIONS',
                   'android.permission.FOREGROUND_SERVICE'):
    if not any(node.tag == 'uses-permission' and node.get(ANDROID + 'name') == permission for node in root):
        node = ET.Element('uses-permission')
        node.set(ANDROID + 'name', permission)
        if permission == 'android.permission.NEARBY_WIFI_DEVICES':
            node.set(ANDROID + 'usesPermissionFlags', 'neverForLocation')
        root.insert(permission_index, node)
        permission_index += 1
# Keep every permission before <application>, including INTERNET from Capacitor's template.
permission_nodes = [node for node in list(root) if node.tag == 'uses-permission']
for node in permission_nodes:
    root.remove(node)
application_index = list(root).index(application)
for offset, node in enumerate(permission_nodes):
    root.insert(application_index + offset, node)
receiver_name = '.IrminsulPairingReplyReceiver'
if not any(node.tag == 'receiver' and node.get(ANDROID + 'name') == receiver_name for node in application):
    receiver = ET.SubElement(application, 'receiver')
    receiver.set(ANDROID + 'name', receiver_name)
    receiver.set(ANDROID + 'exported', 'false')
    intent_filter = ET.SubElement(receiver, 'intent-filter')
    ET.SubElement(intent_filter, 'action').set(ANDROID + 'name', 'app.irminsul.companion.action.PAIR_ADB')
# Re-serialize the final manifest additions.
manifest.write_text('<?xml version="1.0" encoding="utf-8"?>\n' + ET.tostring(root, encoding='unicode'))
# Capacitor's generated template is Java-only. Add Kotlin compilation for our plugin.
root_gradle = Path('android/build.gradle')
root_text = root_gradle.read_text()
if 'kotlin-gradle-plugin' not in root_text:
    needle = "classpath 'com.android.tools.build:gradle:8.2.1'"
    if needle not in root_text:
        raise SystemExit('Unexpected Capacitor root Gradle template; could not add Kotlin plugin')
    root_text = root_text.replace(needle, needle + "\n        classpath 'org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.22'")
    root_gradle.write_text(root_text)
if 'https://jitpack.io' not in root_text:
    marker = "allprojects {\n    repositories {\n        google()\n        mavenCentral()\n    }\n}"
    if marker not in root_text:
        raise SystemExit('Unexpected Gradle repositories block; could not add JitPack')
    root_text = root_text.replace(marker, "allprojects {\n    repositories {\n        google()\n        mavenCentral()\n        maven { url 'https://jitpack.io' }\n    }\n}")
    root_gradle.write_text(root_text)
app_gradle = Path('android/app/build.gradle')
app_text = app_gradle.read_text()
if "apply plugin: 'kotlin-android'" not in app_text:
    app_text = app_text.replace("apply plugin: 'com.android.application'", "apply plugin: 'com.android.application'\napply plugin: 'kotlin-android'")
    compile_settings = "\n    compileOptions {\n        sourceCompatibility JavaVersion.VERSION_17\n        targetCompatibility JavaVersion.VERSION_17\n    }\n    kotlinOptions { jvmTarget = '17' }\n"
    app_text = app_text.replace("\n}\n\nrepositories {", compile_settings + "}\n\nrepositories {", 1)
    app_text = app_text.replace('dependencies {', '''dependencies {
    implementation "org.jetbrains.kotlin:kotlin-stdlib:1.9.22"
    implementation 'com.github.MuntashirAkon:libadb-android:3.1.1'
    implementation 'org.conscrypt:conscrypt-android:2.5.3'
    implementation 'org.bouncycastle:bcpkix-jdk15to18:1.81' ''')
    app_gradle.write_text(app_text)
else:
    # Keep reruns idempotent if Kotlin was already enabled in the generated app.
    if 'libadb-android' not in app_text:
        app_text = app_text.replace('dependencies {', '''dependencies {
    implementation "org.jetbrains.kotlin:kotlin-stdlib:1.9.22"
    implementation 'com.github.MuntashirAkon:libadb-android:3.1.1'
    implementation 'org.conscrypt:conscrypt-android:2.5.3'
    implementation 'org.bouncycastle:bcpkix-jdk15to18:1.81' ''')
        app_gradle.write_text(app_text)
print('Registered Irminsul native share and Wireless ADB plugins; enabled Kotlin, ADB dependencies, permissions, and SEND/VIEW share filters')
