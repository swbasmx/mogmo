package com.swbasmx.mogmo

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.swbasmx.mogmo.databinding.ActivityAboutBinding
import com.swbasmx.mogmo.util.ThemeManager

class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyAccent(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(top = bars.top, bottom = bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.1.0"
        } catch (_: Exception) {
            "1.1.0"
        }
        binding.version.text = getString(R.string.about_version, version)

        val openGithub = {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/swbasmx/mogmo")))
        }
        binding.githubLink.setOnClickListener { openGithub() }
        binding.openSourceRow.setOnClickListener { openGithub() }
    }
}
