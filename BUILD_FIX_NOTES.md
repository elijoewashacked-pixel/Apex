# Historical Build Fix Notes

Earlier 0.3.x builds encountered a Minecraft 1.21.11 `MouseButtonEvent` signature mismatch and a malformed Gradle settings file in the GitHub repository. The 0.4.0-alpha source keeps the 1.21.11 `mouseClicked(MouseButtonEvent, boolean)` signature.

If an old workflow still reports the previous `mouseClicked(double, double, int)` error, confirm that GitHub is building the latest committed `src/client/java/com/apex/client/ApexClientScreen.java`.
