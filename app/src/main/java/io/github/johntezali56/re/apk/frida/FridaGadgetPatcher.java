 * "frida-gadget")} call is wired into the app's Application class.
 *
 * <p>The load call goes into {@code onCreate()}, not {@code <clinit>}: the
 * engine's framework hooks resolve against the app classloader, which only
 * becomes available after {@code Application.attachBaseContext()}. Loading
 * earlier triggers the classloader race described in the engine's
 * troubleshooting docs. The dex patch follows the same rename-and-wrap
 * pattern used for the il2cpp dumper: an existing {@code onCreate} is renamed
 * and replaced by a wrapper that loads the gadget and then calls the
 * original, so no register counting is needed and the original body (including
 * its own super call) is untouched.</p>
 *
 * <p>The engine bundle (25 MB, arm64 gadget) is downloaded on first use from
 * the official release and cached under filesDir/frida; gadgets for other
 * ABIs are pulled from the matching official Frida release. The bundle never
 * ships inside MP-Manager's own APK.</p>