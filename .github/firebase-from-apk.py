"""Recreate Google Services build inputs from the last published Android APK."""
import json
import re
import subprocess
import sys
from pathlib import Path

aapt2, apk, output = sys.argv[1:]
resources = subprocess.check_output([aapt2, "dump", "resources", apk], text=True)
names = {
    "gcm_defaultSenderId", "google_api_key", "google_app_id",
    "google_storage_bucket", "project_id",
}
values = {
    match[1]: json.loads(match[2])
    for match in re.finditer(
        r'resource [^\n]*? string/(\w+)\b[^\n]*\n\s*\([^\n]*?\)\s*("[^\n]+")',
        resources,
    )
    if match[1] in names
}
if values.keys() != names:
    raise SystemExit("Published APK does not contain the expected Firebase resources")
config = {
    "project_info": {
        "project_number": values["gcm_defaultSenderId"],
        "project_id": values["project_id"],
        "storage_bucket": values["google_storage_bucket"],
    },
    "client": [{
        "client_info": {
            "mobilesdk_app_id": values["google_app_id"],
            "android_client_info": {"package_name": "com.example.demandregistersearch"},
        },
        "api_key": [{"current_key": values["google_api_key"]}],
    }],
    "configuration_version": "1",
}
Path(output).write_text(json.dumps(config), encoding="utf-8")
