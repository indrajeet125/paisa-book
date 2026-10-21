# R8 rules for the release build.
# Room, WorkManager, kotlinx-serialization, Navigation 3 and ML Kit ship their own consumer rules,
# so nothing extra is needed for them. Add a rule here only for code reached by reflection.

# Keep line numbers so a crash report from a release build can be read.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
