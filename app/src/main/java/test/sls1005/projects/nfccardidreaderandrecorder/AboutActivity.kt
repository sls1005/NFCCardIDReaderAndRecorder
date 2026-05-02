package test.sls1005.projects.nfccardidreaderandrecorder

import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.mikepenz.aboutlibraries.LibsBuilder

class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            enableEdgeToEdge()
        }
        setContentView(R.layout.activity_about)
        findViewById<MaterialToolbar>(R.id.toolbar).also {
            setSupportActionBar(it)
        }
        title = "About"
        findViewById<MaterialButton>(R.id.show_libs).setOnClickListener {
            LibsBuilder().start(this@AboutActivity)
        }
    }
}