package com.insightzz.alertService.config.openapi;

/**
 * Example JSON bodies for Swagger (F22). DPC values follow the local run in docs/DEPLOYMENTS.md
 * (DPC UTCL-Baga, asset 101, Wheel Missing LEFT wheel 3); the ACK follows CONTRACTS 3.4.
 * The bodies are exactly what the code sends and accepts today (field names, nulls included).
 */
public final class ApiExamples {

    public static final String ALERT_ID = "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34";

    // ---- 3.1 create ----
    public static final String CREATE_DPC_REQUEST = """
            {
              "product": "DPC",
              "projectLocation": "UTCL-Baga",
              "payload": {
                "assetId": 101,
                "plant": "UTCL-Baga",
                "defectType": "Wheel Missing",
                "defectSide": "LEFT",
                "wheelCount": 3,
                "defectImageUrl": "https://upload.wikimedia.org/wikipedia/commons/3/3f/Fronalpstock_big.jpg",
                "createDateTime": "2026-12-15 20:15:00"
              }
            }""";

    public static final String CREATE_CONVEYOR_REQUEST = """
            {
              "product": "CONVEYOR",
              "projectLocation": "Conveyor-Site-1",
              "payload": {
                "assetId": 205,
                "plant": "Conveyor-Site-1",
                "defectType": "Belt Tear",
                "defectSize": "45 mm",
                "defectSide": "TOP",
                "defectReason": "Longitudinal tear near splice",
                "defectImageUrl": "https://upload.wikimedia.org/wikipedia/commons/3/3f/Fronalpstock_big.jpg",
                "createDateTime": "2026-12-15 20:15:00"
              }
            }""";

    public static final String CREATE_SUCCESS = """
            {
              "status": "SUCCESS",
              "message": "Alert Created",
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34"
            }""";

    // ---- 3.2 button action ----
    public static final String ACTION_RAISE = """
            {
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "assetId": "101",
              "sessionId": "919800000001",
              "action": "Raise Alarm",
              "actionSender": { "name": "Ravi Kumar", "empId": "919800000001" }
            }""";

    public static final String ACTION_SKIP = """
            {
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "assetId": "101",
              "sessionId": "919800000001",
              "action": "Skip Defect",
              "actionSender": { "name": "Ravi Kumar", "empId": "919800000001" }
            }""";

    public static final String ACTION_FALSE = """
            {
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "assetId": "101",
              "sessionId": "919800000001",
              "action": "False Defect",
              "actionSender": { "name": "Ravi Kumar", "empId": "919800000001" }
            }""";

    public static final String ACTION_SUCCESS = """
            {
              "status": "SUCCESS",
              "message": "Action received successfully",
              "assetId": "101",
              "productType": "DPC",
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "actionSenderName": "Ravi Kumar",
              "actionTime": "15 Dec 8:16 PM"
            }""";

    public static final String ACTION_SUCCESS_FALSE = """
            {
              "status": "SUCCESS",
              "message": "Sent to the Insightzz Vision Team for Review",
              "assetId": "101",
              "productType": "DPC",
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "actionSenderName": "Ravi Kumar",
              "actionTime": "15 Dec 8:16 PM"
            }""";

    public static final String ACTION_IGNORED = """
            {
              "status": "IGNORED",
              "message": "Action already processed",
              "assetId": "101",
              "productType": "DPC",
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "actionSenderName": "Ravi Kumar",
              "actionTime": "15 Dec 8:16 PM"
            }""";

    // ---- 3.3 poll ----
    public static final String PENDING_SUCCESS = """
            {
              "status": "SUCCESS",
              "productType": "DPC",
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "assetId": "101",
              "action": "Raise Alarm",
              "action_sender_name": "Ravi Kumar",
              "action_time": "2026-12-15T20:16:05.412"
            }""";

    public static final String PENDING_NO_DATA = """
            {
              "status": "NO_DATA",
              "productType": null,
              "alertId": null,
              "assetId": null,
              "action": null,
              "action_sender_name": null,
              "action_time": null
            }""";

    // ---- 3.4 ACK ----
    public static final String ACK_SUCCESS_REQUEST = """
            {
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "location": "UTCL-Baga",
              "status": "SUCCESS",
              "feedback": "Alarm raised for 120 s"
            }""";

    public static final String ACK_FAILURE_REQUEST = """
            {
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "location": "UTCL-Baga",
              "status": "FAILURE",
              "feedback": "PLC not reachable"
            }""";

    public static final String ACK_SUCCESS = """
            {
              "status": "SUCCESS",
              "productType": "DPC",
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "feedback": "Alarm raised for 120 s"
            }""";

    public static final String ACK_FAILURE = """
            {
              "status": "FAILURE",
              "productType": "DPC"
            }""";

    public static final String ACK_FAILURE_UNKNOWN = """
            {
              "status": "FAILURE"
            }""";

    // ---- 3.5 Zotoc bot queries (conveyor) ----
    public static final String STATUS_CONVEYOR = """
            {
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "productType": "CONVEYOR",
              "assetId": "205",
              "plant": "Conveyor-Site-1",
              "status": "ACTION_RECEIVED",
              "action": "Raise Alarm",
              "actionTime": "2026-12-15T20:16:05.412",
              "actionSender": { "name": "Ravi Kumar", "empId": "919800000001" }
            }""";

    public static final String DETAILS_CONVEYOR = """
            {
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "productType": "CONVEYOR",
              "assetId": "205",
              "plant": "Conveyor-Site-1",
              "defectType": "Belt Tear",
              "defectSize": "45 mm",
              "defectSide": "TOP",
              "status": "ACTION_RECEIVED",
              "action": "Raise Alarm",
              "actionTime": "2026-12-15T20:16:05.412",
              "actionSender": { "name": "Ravi Kumar", "empId": "919800000001" }
            }""";

    public static final String HISTORY_CONVEYOR = """
            {
              "alertId": "3f6d2c1a-8b4e-4f7a-9c2d-5e1b7a9f0c34",
              "productType": "CONVEYOR",
              "assetId": "205",
              "plant": "Conveyor-Site-1",
              "action": "Raise Alarm",
              "status": "ACTION_COMPLETED",
              "actionTime": "2026-12-15T20:16:05.412",
              "completedTime": "2026-12-15T20:18:07.950",
              "actionSender": { "name": "Ravi Kumar", "empId": "919800000001" }
            }""";

    // ---- errors (Spring's default error body) ----
    public static final String ERROR_500 = """
            {
              "timestamp": "2026-12-15T14:46:05.412+00:00",
              "status": 500,
              "error": "Internal Server Error",
              "path": "/api/alerts/action"
            }""";

    private ApiExamples() {
    }
}
