package com.automsg.simple.scheduler

object IpcContract {
    const val MODULE_PACKAGE = "com.automsg.simple"
    const val ACTION_TRIGGER_TASK = "com.automsg.simple.ACTION_TRIGGER_TASK"
    const val ACTION_EXECUTE_UI_SEND = "com.automsg.simple.ACTION_EXECUTE_UI_SEND"
    const val ACTION_TASK_RESULT = "com.automsg.simple.ACTION_TASK_RESULT"

    const val EXTRA_PAYLOAD_JSON = "ams_payload_json"
    const val EXTRA_SILENT_MODE = "ams_silent_mode"
    const val EXTRA_TOKEN = "ams_token"
    const val SHARED_TOKEN = "AMS_SIMPLE_V1_TOKEN"

    const val EXTRA_TASK_ID = "task_id"
    const val EXTRA_PACKAGE_NAME = "package_name"
    const val EXTRA_TARGET_NAME = "target_name"
    const val EXTRA_RUN_MODE = "run_mode"
    const val EXTRA_SUCCESS = "success"
    const val EXTRA_DETAIL = "detail"
}
