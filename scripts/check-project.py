"""Check source-level project invariants. Does not simulate iOS or Android."""
from pathlib import Path
import json
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
def data(path): return (ROOT / path).read_text()
manifest = ET.fromstring(data('android/app/src/main/AndroidManifest.xml'))
assert not manifest.findall('.//uses-permission'), 'Unexpected requested Android permission'
ns = '{http://schemas.android.com/apk/res/android}'
assert manifest.find('application').get(ns+'allowBackup') == 'false'
assert [a.get(ns+'name') for a in manifest.findall('.//action')] == ['android.intent.action.MAIN']
android = data('android/app/src/main/java/com/grapsee/phone/MainActivity.kt')
ios = data('ios/GrapseePhone/PhoneHome.swift')
assert android.count('Intent.ACTION_DIAL') == 1 and 'Intent.ACTION_CALL' not in android
assert 'Uri.fromParts("tel", number, null)' in android
assert ios.count('openURL(url)') == 1 and 'URL(string:"tel:"+n)' in ios
assert 'CNContactStore' not in ios and 'CallKit' not in ios
props = data('android/gradle/wrapper/gradle-wrapper.properties')
assert re.search(r'^distributionSha256Sum=[0-9a-f]{64}$',props,re.M)
project = data('ios/GrapseePhone.xcodeproj/project.pbxproj')
scheme = ET.fromstring(data('ios/GrapseePhone.xcodeproj/xcshareddata/xcschemes/GrapseePhone.xcscheme'))
for product in scheme.findall('.//BuildableReference'):
    assert product.attrib['BlueprintIdentifier'] in project
for path in ['GrapseePhoneApp.swift','PhoneHome.swift','LineStore.swift','Core/DialRules.swift','Assets.xcassets']:
    assert ('"'+path+'"') in project and (ROOT/'ios/GrapseePhone'/path).exists()
for path in (ROOT/'ios/GrapseePhone/Assets.xcassets').rglob('Contents.json'):
    record=json.loads(path.read_text())
    assert record['info']['version']==1
    for item in record.get('images',[]):
        assert (path.parent/item['filename']).is_file()
assert all(str(p).find('xcuserdata')<0 for p in (ROOT/'ios/GrapseePhone.xcodeproj').rglob('*'))
print("PASS: manifest, handoff boundaries, pinned Gradle, shared Xcode scheme, sources and assets")
