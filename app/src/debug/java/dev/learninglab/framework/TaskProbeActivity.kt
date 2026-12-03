package dev.learninglab.framework

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import java.util.UUID

abstract class TaskLogActivity : Activity() {
    private val instanceId = UUID.randomUUID().toString().take(8)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "${javaClass.simpleName} · $instanceId"
            textSize = 24f
        })
        record("create")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        record("new_intent")
    }

    override fun onDestroy() {
        record("destroy")
        super.onDestroy()
    }

    protected fun record(event: String) {
        val token = intent.getStringExtra("task_token").orEmpty()
        val stage = intent.getStringExtra("task_stage") ?: "initial"
        Log.i(
            "TaskLab",
            "token=$token event=$event component=${javaClass.simpleName} " +
                "instance=$instanceId task=$taskId stage=$stage",
        )
    }

    protected fun target(type: Class<out Activity>, stage: String): Intent =
        Intent(this, type).putExtras(intent).putExtra("task_stage", stage)
}

class TaskProbeActivity : TaskLogActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null || intent.getStringExtra("task_stage") == "final") return
        when (intent.getStringExtra("task_case")) {
            "standard" -> startActivity(target(TaskProbeActivity::class.java, "final"))
            "top" -> startActivity(
                target(TaskProbeActivity::class.java, "final").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
            "clear", "clear_top", "buried_top" -> startActivity(target(TaskOverlayActivity::class.java, "overlay"))
        }
    }

    override fun onResume() {
        super.onResume()
        if (intent.getStringExtra("task_stage") == "final") record("settled")
    }
}

class TaskOverlayActivity : TaskLogActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val flags = when (intent.getStringExtra("task_case")) {
            "clear" -> Intent.FLAG_ACTIVITY_CLEAR_TOP
            "clear_top" -> Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            "buried_top" -> Intent.FLAG_ACTIVITY_SINGLE_TOP
            else -> return
        }
        startActivity(target(TaskProbeActivity::class.java, "final").addFlags(flags))
    }
}
