package com.saviu.remap

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var status: TextView
    private lateinit var log: TextView
    private lateinit var barra: SeekBar
    private val prefs by lazy { getSharedPreferences("remap", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }
        status = TextView(this).apply { textSize = 18f }
        log = TextView(this)
        val test = EditText(this).apply { hint = "Teste aqui: á à ã ê ç ?" }

        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
        val imm = getSystemService(InputMethodManager::class.java)

        layout.addView(status)
        layout.addView(button("1. Ativar o Remap ABNT2") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        layout.addView(button("2. Escolher teclado") { imm.showInputMethodPicker() })
        layout.addView(test)
        layout.addView(log)
        layout.addView(button("Definir tecla de ´ `") { learn("acute", test) })
        layout.addView(button("Definir tecla de ~ ^") { learn("tilde", test) })
        layout.addView(button("Restaurar padrão ABNT2") {
            prefs.edit().remove("acute").remove("tilde").remove("learn").apply()
        })

        val salvo = prefs.getInt("db", 0)
        val rotulo = TextView(this).apply { text = "Volume extra: +$salvo dB"; textSize = 18f }
        barra = SeekBar(this).apply { max = 15; progress = salvo }
        barra.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, valor: Int, usuario: Boolean) {
                rotulo.text = "Volume extra: +$valor dB"
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) = volumeExtra(s.progress)
        })
        layout.addView(rotulo)
        layout.addView(barra)
        layout.addView(button("Desligar volume extra") {
            barra.progress = 0
            volumeExtra(0)
        })
        setContentView(ScrollView(this).apply { addView(layout) })
        if (salvo > 0) volumeExtra(salvo)
    }

    private fun volumeExtra(db: Int) {
        prefs.edit().putInt("db", db).apply()
        val intent = Intent(this, BoostService::class.java)
        if (db == 0) stopService(intent)
        else if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent)
        else startService(intent)
    }

    private fun learn(name: String, test: EditText) {
        prefs.edit().putString("learn", name).apply()
        test.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        prefs.registerOnSharedPreferenceChangeListener(this)
        barra.progress = prefs.getInt("db", 0)
        refresh()
    }

    override fun onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refresh()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) = refresh()

    private fun refresh() {
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        status.text = if (current?.startsWith("$packageName/") == true) "Status: ATIVO" else "Status: inativo"
        val waiting = if (prefs.contains("learn")) "\nAperte agora a tecla no teclado físico..." else ""
        log.text = "Última tecla: ${prefs.getString("last", "-")}$waiting"
    }
}
