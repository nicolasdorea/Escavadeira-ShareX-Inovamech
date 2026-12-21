package com.escavadeira.controle

import android.content.Context

enum class Pattern(val label: String, val desc: String) {
    ISO("ISO", "Esquerda: giro e braço. Direita: lança e caçamba."),
    SAE("SAE", "Esquerda: giro e lança. Direita: braço e caçamba."),
}

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("controle", Context.MODE_PRIVATE)
    var pattern: Pattern get() = Pattern.entries[p.getInt("padrao", 0).coerceIn(0, 1)]; set(v) = p.edit().putInt("padrao", v.ordinal).apply()
    var haptics: Boolean get() = p.getBoolean("vibrar", true); set(v) = p.edit().putBoolean("vibrar", v).apply()
    var expo: Float get() = p.getFloat("expo", .4f); set(v) = p.edit().putFloat("expo", v).apply()
    var speed: Int get() = p.getInt("velocidade", 70); set(v) = p.edit().putInt("velocidade", v).apply()
    var lastAddress: String? get() = p.getString("ultimo", null); set(v) = p.edit().putString("ultimo", v).apply()
    var lastName: String get() = p.getString("ultimo_nome", "Escavadeira") ?: "Escavadeira"; set(v) = p.edit().putString("ultimo_nome", v).apply()
    var autoReconnect: Boolean get() = p.getBoolean("reconectar", true); set(v) = p.edit().putBoolean("reconectar", v).apply()
}
