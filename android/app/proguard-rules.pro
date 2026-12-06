# R8 rules for release builds (R8 full mode, code + resource shrinking).
#
# The app uses no reflection, Gson/Moshi, ads or in-app billing. Workout history
# is stored as JSON written and read by hand in WorkoutRecord.toJson()/fromJson(),
# so obfuscated field names are safe. AndroidX, Material and Konfetti ship their
# own consumer rules, so they no longer need blanket -keep rules here (those
# rules stopped R8 from shrinking the libraries at all).

# Keep line numbers so Play Console crash reports can be de-obfuscated with the
# uploaded mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Konfetti references classes that don't exist on Android; nothing to keep.
-dontwarn nl.dionsegijn.konfetti.**
