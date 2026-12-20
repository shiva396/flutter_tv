"""Generate a disposable lab package from a clean copy of the launcher."""
from pathlib import Path
import shutil
import sys

root = Path(sys.argv[1])
root.mkdir(parents=True, exist_ok=False)
for name in ('lib', 'android'):
    shutil.copytree(name, root/name, ignore=shutil.ignore_patterns('.gradle','.kotlin','build'))
for name in ('pubspec.yaml','pubspec.lock'):
    shutil.copy(name,root)

def edit(path, old, new):
    file = root/path
    body = file.read_text()
    assert body.count(old) == 1, old
    file.write_text(body.replace(old,new))

edit('android/app/build.gradle.kts', 'applicationId = "dev.shiva.flutter_tv"',
     'applicationId = "dev.shiva.tvstudy"')
manifest='android/app/src/main/AndroidManifest.xml'
edit(manifest, 'android:label="Flutter TV"', 'android:label="Memory study"')
edit(manifest, 'android.intent.category.HOME"/>'+'\n                <category android:name="android.intent.category.DEFAULT',
     'dev.shiva.tvstudy.TEST')
edit(manifest,'        <activity\n', '''        <activity android:name=".BlankActivity" android:exported="true"
            android:theme="@style/NormalTheme" android:screenOrientation="landscape"/>
        <activity android:name=".LeanActivity" android:exported="true"
            android:theme="@style/LaunchTheme" android:screenOrientation="landscape"
            android:hardwareAccelerated="false" android:launchMode="singleTask"
            android:taskAffinity="" />
        <activity
''')
kt='android/app/src/main/kotlin/dev/shiva/flutter_tv/MainActivity.kt'
edit(kt,'class MainActivity : FlutterActivity() {','''class BlankActivity : android.app.Activity()
class LeanActivity : MainActivity()
open class MainActivity : FlutterActivity() {
    override fun getInitialRoute() = intent.getStringExtra("stage") ?: "F"
''')
edit(kt, 'info.packageName == packageName ||','info.packageName == packageName || info.packageName == "dev.shiva.flutter_tv" ||')
edit('lib/main.dart','void main() => runApp(const FlutterTV());', '''final stage = WidgetsBinding.instance.platformDispatcher.defaultRouteName;
void main() {
  WidgetsFlutterBinding.ensureInitialized();
  if (stage == 'B') return runApp(const SizedBox.shrink());
  if (stage == 'C') {
    return runApp(const Directionality(textDirection: TextDirection.ltr,
      child: CustomPaint(painter: HomeBackdrop(TvSkin.canopy),
        child: Padding(padding: EdgeInsets.fromLTRB(58,32,0,0),
          child: Text('Flutter TV', style: TextStyle(fontFamily:'Roboto',
            color:ink,fontSize:30,fontWeight:FontWeight.w600))))));
  }
  runApp(const FlutterTV());
}''')
edit('lib/main.dart','color: background,\n    textStyle:',"initialRoute: '/', color: background,\n    textStyle:")
edit('lib/main.dart','child: StatusBar(', "child: stage == 'D' || stage == 'E' ? const SizedBox.shrink() : StatusBar(")
edit('lib/dashboard.dart',"import 'apps.dart';","import 'main.dart' show stage;\nimport 'apps.dart';")
edit('lib/dashboard.dart',"return Focus(\n      key: ValueKey(id),","if (stage == 'D') return child(false);\n    return Focus(\n      key: ValueKey(id),")
edit('lib/dashboard.dart',"image: e.id.startsWith('local:')","image: stage == 'D' || e.id.startsWith('local:')")
edit('lib/dashboard.dart','child: image == null',"child: stage == 'D' ? const SizedBox.shrink() : image == null")
