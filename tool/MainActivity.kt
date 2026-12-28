package com.nozomilaq.tierly
import android.content.Context
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
class MainActivity : FlutterActivity() {
 override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
  super.configureFlutterEngine(flutterEngine)
  MethodChannel(flutterEngine.dartExecutor.binaryMessenger,"tierly/migration").setMethodCallHandler { call,result ->
   if(call.method=="readLegacyData") {
    val p=getSharedPreferences("tierly_preferences",Context.MODE_PRIVATE)
    result.success(mapOf("tier_lists" to (p.getString("tier_lists","[]")?:"[]"),"theme_mode" to p.getInt("theme_mode",1)))
   } else result.notImplemented()
  }
 }
}
