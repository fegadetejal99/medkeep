#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
dir=$(mktemp -d)
echo "QA build in $dir"
mkdir "$dir/app"
cp -R gradle gradlew *.gradle.kts gradle.properties "$dir/"
cp -R app/src app/build.gradle.kts "$dir/app/"
grep '^sdk.dir=' local.properties >"$dir/local.properties"
cp qa/DevicePack.kt "$dir/app/src/main/kotlin/"
cd "$dir"
python3 - <<'PY'
from pathlib import Path
p=Path('app/build.gradle.kts')
s=p.read_text()
assert 'applicationId = "com.medkeep.app"' in s
p.write_text(s.replace('applicationId = "com.medkeep.app"', 'applicationId = "com.medkeep.app.review"'))
p=Path('app/src/main/AndroidManifest.xml')
p.write_text(p.read_text().replace('@string/app_name','MedKeep QA').replace('</manifest>', '<instrumentation android:name="com.medkeep.app.qa.DevicePack" android:targetPackage="com.medkeep.app.review" /></manifest>'))
PY
./gradlew --offline assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/*.apk
adb shell pm clear com.medkeep.app.review
adb shell am instrument -w com.medkeep.app.review/com.medkeep.app.qa.DevicePack | tee results.txt
python3 "$root/qa/screens.py" | tee screens.txt
grep -q 'delete_isolation=PASS' results.txt
! grep -Eq '=FAIL|=ERROR|fatal=' results.txt
