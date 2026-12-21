#!/bin/bash
# Tulis ulang resource (warna, tema, ikon). Jalankan dari folder project.
set -e
cat > res/values/styles.xml <<'E'
<resources>
    <color name="ink">#0E1412</color><color name="paper">#F4F6F3</color><color name="aksen">#F2B705</color>
    <color name="page">@color/paper</color>
    <style name="App" parent="@android:style/Theme.Material.Light.NoActionBar">
        <item name="android:windowBackground">@color/page</item>
        <item name="android:colorAccent">@color/aksen</item>
        <item name="android:windowLightStatusBar">true</item>
        <item name="android:windowLightNavigationBar">true</item>
        <item name="android:windowSplashScreenBackground">@color/page</item>
    </style>
</resources>
E
cat > res/values-night/styles.xml <<'E'
<resources>
    <color name="page">@color/ink</color>
    <style name="App" parent="@android:style/Theme.Material.NoActionBar">
        <item name="android:windowBackground">@color/page</item>
        <item name="android:colorAccent">@color/aksen</item>
        <item name="android:windowSplashScreenBackground">@color/page</item>
    </style>
</resources>
E
cat > res/mipmap-anydpi-v26/ic_launcher.xml <<'E'
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ink"/><foreground android:drawable="@drawable/ic_fg"/><monochrome android:drawable="@drawable/ic_fg"/>
</adaptive-icon>
E
v() { # nama viewport isi
  echo "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\" android:width=\"$2dp\" android:height=\"$2dp\" android:viewportWidth=\"$2\" android:viewportHeight=\"$2\">$3</vector>" > "res/drawable/$1.xml"
}
S='android:strokeWidth="1.9" android:strokeColor="#FFF" android:strokeLineCap="round" android:strokeLineJoin="round"'
v ic_fg 108 '<path android:strokeWidth="7" android:strokeColor="#F2B705" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M38,70 C30,56 40,50 50,54 C62,59 70,54 64,46 C60,40 64,36 70,37"/><path android:fillColor="#F4F6F3" android:pathData="M70,30 a7,7 0,1 0,0.01 0z"/>'
v ic_run 24 "<path $S android:pathData=\"M5,19 C2,14 6,12 10,13.5 C15,15.5 18,13 15.5,10 C14,8 15.5,6 18,6\"/><path android:fillColor=\"#FFF\" android:pathData=\"M18,3.5 a2.5,2.5 0,1 0,0.01 0z\"/>"
v ic_list 24 "<path $S android:pathData=\"M4,6h16M4,12h16M4,18h10\"/>"
v ic_set 24 "<path $S android:pathData=\"M4,8h8M18,8h2M4,16h2M12,16h8M15,5.2a2.8,2.8 0,1 0,0.01 0zM9,13.2a2.8,2.8 0,1 0,0.01 0z\"/>"
v ic_back 24 "<path $S android:pathData=\"M15,5l-7,7l7,7\"/>"
v ic_down 24 "<path $S android:pathData=\"M5,9l7,7l7,-7\"/>"
F='android:fillColor="#FFF"'
v ic_music 24 "<path $S android:pathData=\"M9,17.5V6l10,-2v11.5M9,17.5a2.6,2.6 0,1 1,-5.2 0a2.6,2.6 0,1 1,5.2 0zM19,15.5a2.6,2.6 0,1 1,-5.2 0a2.6,2.6 0,1 1,5.2 0z\"/>"
v ic_play 24 "<path $F android:pathData=\"M7,4.8c0,-0.9 1,-1.4 1.7,-0.9l10.6,7.2c0.7,0.4 0.7,1.4 0,1.8L8.700,20.1C8,20.600 7,20.100 7,19.200z\"/>"
v ic_pause 24 "<path $F android:pathData=\"M7,4.500h2.500a1,1 0,0 1,1 1v13a1,1 0,0 1,-1 1H7a1,1 0,0 1,-1 -1v-13a1,1 0,0 1,1 -1zM14.500,4.500H17a1,1 0,0 1,1 1v13a1,1 0,0 1,-1 1h-2.500a1,1 0,0 1,-1 -1v-13a1,1 0,0 1,1 -1z\"/>"
v ic_next 24 "<path $F android:pathData=\"M5,6.200c0,-0.800 0.900,-1.300 1.600,-0.800l8.400,5.800c0.600,0.400 0.600,1.200 0,1.600l-8.400,5.800c-0.700,0.500 -1.600,0 -1.600,-0.800zM17,5h2v14h-2z\"/>"
v ic_prev 24 "<path $F android:pathData=\"M19,6.200c0,-0.800 -0.900,-1.300 -1.600,-0.800l-8.400,5.800c-0.600,0.400 -0.600,1.200 0,1.600l8.400,5.800c0.700,0.500 1.600,0 1.600,-0.800zM7,5H5v14h2z\"/>"
v ic_fwd 24 "<path $S android:pathData=\"M9,5l7,7l-7,7\"/>"
v ic_lock 24 "<path $S android:pathData=\"M7,10.5V8a5,5 0,0 1,10 0v2.5M6.5,10.500h11a1.500,1.500 0,0 1,1.500 1.500v6.500a1.500,1.500 0,0 1,-1.500 1.500h-11a1.500,1.500 0,0 1,-1.500 -1.500v-6.500a1.500,1.500 0,0 1,1.500 -1.500z\"/>"
v ic_here 24 "<path $S android:pathData=\"M12,3v3M12,18v3M3,12h3M18,12h3M12,6.500a5.500,5.500 0,1 0,0.01 0z\"/>"
v ic_route 24 "<path $S android:pathData=\"M6,16.500V9a3.500,3.500 0,0 1,7 0v6a3.500,3.500 0,0 0,7 0V7.500M6,16.500a2,2 0,1 0,0.01 0zM20,3.500a2,2 0,1 0,0.01 0z\"/>"
v ic_share 24 "<path $S android:pathData=\"M12,14V4M8,7.500l4,-3.500l4,3.500M5,12v6.500a1.500,1.500 0,0 0,1.500 1.500h11a1.500,1.500 0,0 0,1.500 -1.500V12\"/>"
v ic_undo 24 "<path $S android:pathData=\"M8,5L4,9l4,4M4,9h10a5.500,5.500 0,0 1,0 11h-3\"/>"
v ic_stop 24 "<path $F android:pathData=\"M7.500,6h9a1.500,1.500 0,0 1,1.500 1.500v9a1.500,1.500 0,0 1,-1.500 1.500h-9a1.500,1.500 0,0 1,-1.500 -1.500v-9a1.500,1.500 0,0 1,1.500 -1.500z\"/>"
v ic_get 24 "<path $S android:pathData=\"M12,4v11M7.500,11l4.500,4.500l4.500,-4.500M5,20h14\"/>"
