# R8 rules for the release build. Most libraries (Room, Firebase, WorkManager, Coil, Compose) ship their own.

# Keep file names and line numbers so Play's crash reports point at the right line.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Credential Manager finds its Play services provider by reflection (Google sign-in).
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** {
  *;
}
