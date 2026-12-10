# Every dependency ships its own consumer rules.

# Keep line numbers so crash reports can be turned back into readable stack traces with the
# build's mapping.txt (R8 retrace). The real source file names are dropped.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
