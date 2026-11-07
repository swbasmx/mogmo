package com.swbasmx.finanzas.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    NOMBRE,
    null,
    VERSION
) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE cuenta (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tipo TEXT NOT NULL,
                nombre TEXT NOT NULL,
                icono TEXT NOT NULL,
                color INTEGER NOT NULL DEFAULT 0,
                direccion TEXT,
                usar_ingresos INTEGER NOT NULL DEFAULT 0,
                creada_en INTEGER NOT NULL,
                archivada INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX idx_cuenta_nombre ON cuenta(nombre COLLATE NOCASE)")
        db.execSQL(
            """
            CREATE TABLE movimiento (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                cuenta_id INTEGER NOT NULL,
                id_externo TEXT,
                categoria TEXT NOT NULL,
                subcategoria TEXT,
                concepto TEXT NOT NULL,
                fecha INTEGER NOT NULL,
                monto_centavos INTEGER NOT NULL,
                cantidad REAL,
                unidad TEXT,
                nota TEXT,
                creado_en INTEGER NOT NULL,
                editado_en INTEGER,
                eliminado INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(cuenta_id) REFERENCES cuenta(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_mov_cuenta ON movimiento(cuenta_id, fecha)")
        db.execSQL(
            "CREATE UNIQUE INDEX idx_mov_externo ON movimiento(cuenta_id, id_externo) " +
                "WHERE id_externo IS NOT NULL AND id_externo <> ''"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versión 1: sin migraciones todavía.
    }

    companion object {
        const val NOMBRE = "finanzas.db"
        const val VERSION = 1
    }
}
