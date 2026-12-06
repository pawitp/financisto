# R8 rules for the release build, on top of proguard-android-optimize.txt
# and the rules that the libraries ship.

# --- The ORM in ru.orangesoftware.orb maps entities by reflection ---------
# EntityManager reads the public fields of each @Entity (inherited ones too)
# and uses a field's name as its column name when it has no @Column, and the
# class's simple name as the table name when it has no @Table. Queries also
# name fields as strings. So entity classes, their no-argument constructors
# and the fields of the model classes keep their names.
# Keep every field, not only the public ones: R8 may otherwise make a private
# field public and drop its annotations, and the ORM then maps it as a column
# (a private @Transient DecimalFormat in Currency crashed the app at start).
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keep @interface javax.persistence.** { *; }
-keep @javax.persistence.Entity class * {
    public <init>();
    <fields>;
}
-keepclassmembers class ru.orangesoftware.financisto.model.** {
    public <init>();
    <fields>;
}
# MyEntityActivity and MyEntityManager create entities with
# getDeclaredConstructor().newInstance().
-keepclassmembers class * extends ru.orangesoftware.financisto.model.MyEntity {
    <init>();
}

# --- Enums whose names are stored in the database and in preferences ------
# (account types, transaction statuses, periods, ...)
-keepclassmembers enum ru.orangesoftware.financisto.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# --- Serializable objects passed in intents and saved state ---------------
-keepclassmembers class ru.orangesoftware.** implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Keep file and line numbers in crash reports; rename the source file.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
