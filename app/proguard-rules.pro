# Mogmo no usa reflexión para modelos ni controladores.
# R8 puede ofuscar y eliminar código no usado; se mantienen los enums
# porque sus nombres se guardan en SQLite y en los snapshots JSON.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
