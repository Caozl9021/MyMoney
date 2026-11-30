//! 手机 + 平板共享同一本账（多设备双向同步）端到端测试。
//!
//! 覆盖：
//! - 发现同空间共享来源 + 下载 format 13 基准全量备份 + 叠加 Overlay 初始化
//! - 非账本所属设备（平板）修改/删除基准老账单，原设备可增量拉取
//! - 账本拥有者（手机）在离线旧 baseRevision 下不能静默覆盖平板写入（必须返回 conflict）
//! - 全量备份清理 ledger_items 后，冲突检测依然通过 ledger_changes 历史生效
//! - 删除 vs 编辑冲突（remote_deleted）及显式 restore 复活
//! - 跨空间隔离校验（不允许读取其他空间的基准备份）

mod common;

use axum::body::Body;
use axum::http::{Method, Request, StatusCode};
use chrono::Utc;
use chrono_tz::Asia::Shanghai;
use chrono::TimeZone;
use serde_json::{json, Value};
use uuid::Uuid;

use mymoney_home::auth::sha256_bytes;

use common::TestEnv;

fn ts(y: i32, m: u32, d: u32, hh: u32, mm: u32) -> i64 {
    Shanghai
        .with_ymd_and_hms(y, m, d, hh, mm, 0)
        .unwrap()
        .timestamp_millis()
}

fn format13_snapshot(exported_at: i64) -> Value {
    json!({
        "kind": "MyMoneyBackup",
        "format": 13,
        "exportedAt": exported_at,
        "bills": [
            {"p": 2000, "ty": "EXPENSE", "t": ts(2026, 10, 2, 12, 0), "me": "早餐", "sp": "", "st": "manual", "fp": "fp0", "cg": "餐饮", "aid": "acc-a1", "al": true, "ak": "bk-0", "tf": 0, "sid": "s0", "rs": "NONE"},
            {"p": 10000, "ty": "EXPENSE", "t": ts(2026, 10, 5, 12, 0), "me": "午饭", "sp": "", "st": "manual", "fp": "fp1", "cg": "餐饮", "aid": "acc-a1", "al": true, "ak": "bk-1", "tf": 0, "sid": "s1", "rs": "NONE"}
        ],
        "assets": {
            "accounts": [
                {"id": "acc-a1", "name": "微信支付", "kind": "PAYMENT", "aliases": [], "sortOrder": 0, "archived": false, "included": true, "initialized": true, "quickSelect": true, "cardTail": "1234", "iconKey": "wallet", "colorHex": "#0070F5", "createdAt": ts(2026, 9, 1, 9, 0), "updatedAt": ts(2026, 10, 1, 9, 0)}
            ],
            "entries": [
                {"id": "e1", "operationId": "op1", "accountId": "acc-a1", "deltaCents": 100000, "kind": "OPENING", "note": "期初", "createdAt": ts(2026, 9, 1, 9, 0)}
            ]
        },
        "ledger": {
            "monthStartDay": 1,
            "expense": [{"n": "餐饮", "s": ["早餐", "午饭"], "i": "utensils", "c": "#E11D48"}],
            "income": [{"n": "工资", "s": [], "i": "briefcase", "c": "#059669"}]
        }
    })
}

async fn upload_backup(
    env: &TestEnv,
    auth: &str,
    epoch: &str,
    snap: &Value,
    backup_id: &str,
) -> (StatusCode, Value) {
    let raw = serde_json::to_vec(snap).unwrap();
    let (status, _, bytes) = env
        .send(
            Request::builder()
                .method(Method::PUT)
                .uri(format!("/v1/backups/{}", backup_id))
                .header("authorization", auth)
                .header("content-type", "application/json")
                .header("content-length", raw.len().to_string())
                .header("x-content-sha256", sha256_bytes(&raw))
                .header("x-space-epoch", epoch)
                .header("x-app-version", "1.11.4/167")
                .body(Body::from(raw))
                .unwrap(),
        )
        .await;
    let body: Value = serde_json::from_slice(&bytes).unwrap_or(Value::Null);
    (status, body)
}

#[allow(clippy::too_many_arguments)]
fn push_item(
    op: &str,
    epoch: Uuid,
    ledger: &str,
    item_id: &str,
    kind: &str,
    base_revision: i64,
    operation: &str,
    content_updated_at: i64,
    payload: Value,
) -> Value {
    json!({
        "operationId": op,
        "epoch": epoch,
        "ledgerId": ledger,
        "itemId": item_id,
        "itemKind": kind,
        "baseRevision": base_revision,
        "operation": operation,
        "schemaVersion": 1,
        "contentUpdatedAt": content_updated_at,
        "payload": payload,
    })
}

async fn push(
    env: &TestEnv,
    auth: &str,
    space_id: &Value,
    epoch: Uuid,
    ledger: &str,
    items: Vec<Value>,
) -> Value {
    let (st, _, res) = env
        .json_req(
            Method::POST,
            "/v1/ledger/push",
            &[("authorization", auth)],
            Some(json!({
                "protocolVersion": 1,
                "spaceId": space_id,
                "ledgerId": ledger,
                "epoch": epoch,
                "items": items,
            })),
        )
        .await;
    assert_eq!(st, StatusCode::OK, "push failed: {}", res);
    res
}

#[tokio::test]
async fn shared_ledger_bootstrap_and_bidirectional_sync() {
    let env = TestEnv::new().await;
    let (_, _, a) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "小米14手机"})),
        )
        .await;
    let (_, _, b) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "小米平板8Pro"})),
        )
        .await;

    let a_auth = format!("Bearer {}", a["token"].as_str().unwrap());
    let b_auth = format!("Bearer {}", b["token"].as_str().unwrap());
    let epoch_str = a["epoch"].as_str().unwrap().to_string();
    let epoch = Uuid::parse_str(&epoch_str).unwrap();
    let shared_ledger = a["deviceId"].as_str().unwrap().to_string();

    // 1) A 上传 format 13 基准全量备份并推一笔新账单 s2。
    let snap = format13_snapshot(ts(2026, 11, 20, 10, 0));
    let raw_bytes = serde_json::to_vec(&snap).unwrap();
    let expected_sha = sha256_bytes(&raw_bytes);
    let backup_id = Uuid::new_v4().to_string();
    let (st, meta) = upload_backup(&env, &a_auth, &epoch_str, &snap, &backup_id).await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(meta["backupSchema"], 13);

    let t1 = ts(2026, 11, 20, 11, 0);
    let r_a1 = push(
        &env,
        &a_auth,
        &a["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_a_0000000000000001",
            epoch,
            &shared_ledger,
            "bill:s2",
            "bill",
            0,
            "put",
            t1,
            json!({"syncId": "s2", "priceCents": 4500, "type": "EXPENSE", "timeMillis": t1, "updatedAt": t1}),
        )],
    )
    .await;
    assert_eq!(r_a1["items"][0]["status"], "ok");
    let rev1 = r_a1["items"][0]["revision"].as_i64().unwrap();
    assert_eq!(rev1, 1);

    // 2) B 发现共享来源并下载基准备份 + 增量 snapshot。
    let (st, _, srcs) = env
        .json_req(
            Method::GET,
            "/v1/ledger/shared/sources",
            &[("authorization", &b_auth)],
            None,
        )
        .await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(srcs["sources"].as_array().unwrap().len(), 1);
    let src = &srcs["sources"][0];
    assert_eq!(src["deviceId"], shared_ledger);
    assert_eq!(src["deviceName"], "小米14手机");
    assert_eq!(src["serverRevision"], 1);
    assert_eq!(src["latestBackup"]["id"], backup_id);
    assert_eq!(src["latestBackup"]["sha256"], expected_sha);

    let (st, _, dl_bytes) = env
        .send(
            Request::builder()
                .method(Method::GET)
                .uri(format!(
                    "/v1/ledger/shared/base-backup?ledgerId={}&backupId={}",
                    shared_ledger, backup_id
                ))
                .header("authorization", b_auth.as_str())
                .body(Body::empty())
                .unwrap(),
        )
        .await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(sha256_bytes(&dl_bytes), expected_sha);

    let (st, _, snap_overlay) = env
        .json_req(
            Method::GET,
            &format!("/v1/ledger/snapshot?ledgerId={}", shared_ledger),
            &[("authorization", &b_auth)],
            None,
        )
        .await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(snap_overlay["serverRevision"], 1);
    assert_eq!(snap_overlay["items"].as_array().unwrap().len(), 1);
    assert_eq!(snap_overlay["items"][0]["itemId"], "bill:s2");

    // 3) 平板 B 修改基准备份老账单 s1、并删除老账单 s0（此前均未进 ledger_items）。
    let t2 = ts(2026, 11, 20, 12, 0);
    let r_b1 = push(
        &env,
        &b_auth,
        &b["spaceId"],
        epoch,
        &shared_ledger,
        vec![
            push_item(
                "op_b_0000000000000001",
                epoch,
                &shared_ledger,
                "bill:s1",
                "bill",
                0,
                "put",
                t2,
                json!({"syncId": "s1", "priceCents": 12000, "type": "EXPENSE", "timeMillis": ts(2026, 10, 5, 12, 0), "updatedAt": t2}),
            ),
            push_item(
                "op_b_0000000000000002",
                epoch,
                &shared_ledger,
                "bill:s0",
                "bill",
                0,
                "delete",
                t2,
                json!({"syncId": "s0"}),
            ),
        ],
    )
    .await;
    assert_eq!(r_b1["items"][0]["status"], "ok");
    assert_eq!(r_b1["items"][1]["status"], "ok");

    // 4) A 从 rev 1 起 pull，应拉到 B 的两条变更。
    let (st, _, pulled_a) = env
        .json_req(
            Method::GET,
            &format!("/v1/ledger/pull?ledgerId={}&after={}", shared_ledger, rev1),
            &[("authorization", &a_auth)],
            None,
        )
        .await;
    assert_eq!(st, StatusCode::OK);
    let changes = pulled_a["changes"].as_array().unwrap();
    assert_eq!(changes.len(), 2);
    assert_eq!(changes[0]["itemId"], "bill:s1");
    assert_eq!(changes[0]["deviceId"], b["deviceId"]);
    assert_eq!(changes[1]["itemId"], "bill:s0");
    assert_eq!(changes[1]["operation"], "delete");

    env.cleanup().await;
}

#[tokio::test]
async fn shared_ledger_owner_cannot_overwrite_peer_without_latest_revision() {
    let env = TestEnv::new().await;
    let (_, _, a) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "A 手机"})),
        )
        .await;
    let (_, _, b) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "B 平板"})),
        )
        .await;

    let a_auth = format!("Bearer {}", a["token"].as_str().unwrap());
    let b_auth = format!("Bearer {}", b["token"].as_str().unwrap());
    let epoch = Uuid::parse_str(a["epoch"].as_str().unwrap()).unwrap();
    let shared_ledger = a["deviceId"].as_str().unwrap().to_string();

    let t1 = ts(2026, 11, 20, 10, 0);
    let r_b = push(
        &env,
        &b_auth,
        &b["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_b_0000000000000010",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            0,
            "put",
            t1,
            json!({"syncId": "s1", "priceCents": 8800, "type": "EXPENSE", "updatedAt": t1}),
        )],
    )
    .await;
    assert_eq!(r_b["items"][0]["status"], "ok");
    let rev_b = r_b["items"][0]["revision"].as_i64().unwrap();

    // A 是 ledger_id 的拥有者，但带着旧 baseRevision 推送修改 -> 绝对不能 fast-forward 覆盖 B！
    let t2 = ts(2026, 11, 20, 10, 5);
    let r_a = push(
        &env,
        &a_auth,
        &a["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_a_0000000000000010",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            0,
            "put",
            t2,
            json!({"syncId": "s1", "priceCents": 9900, "type": "EXPENSE", "updatedAt": t2}),
        )],
    )
    .await;
    assert_eq!(r_a["items"][0]["status"], "conflict");
    assert_eq!(r_a["items"][0]["remoteRevision"], rev_b);
    assert_eq!(r_a["items"][0]["remote"]["payload"]["priceCents"], 8800);

    env.cleanup().await;
}

#[tokio::test]
async fn shared_ledger_conflict_survives_backup_prune() {
    let env = TestEnv::new().await;
    let (_, _, a) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "A 手机"})),
        )
        .await;
    let (_, _, b) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "B 平板"})),
        )
        .await;

    let a_auth = format!("Bearer {}", a["token"].as_str().unwrap());
    let b_auth = format!("Bearer {}", b["token"].as_str().unwrap());
    let epoch_str = a["epoch"].as_str().unwrap().to_string();
    let epoch = Uuid::parse_str(&epoch_str).unwrap();
    let shared_ledger = a["deviceId"].as_str().unwrap().to_string();

    let t1 = ts(2026, 11, 20, 10, 0);
    let r_b = push(
        &env,
        &b_auth,
        &b["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_b_0000000000000020",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            0,
            "put",
            t1,
            json!({"syncId": "s1", "priceCents": 6600, "type": "EXPENSE", "updatedAt": t1}),
        )],
    )
    .await;
    let rev_b = r_b["items"][0]["revision"].as_i64().unwrap();

    // A 上传全量备份，触发 ledger_items 清理（ledger_items 中 bill:s1 被清除）。
    let snap = format13_snapshot(Utc::now().timestamp_millis() + 60_000);
    let (st, _) = upload_backup(
        &env,
        &a_auth,
        &epoch_str,
        &snap,
        &Uuid::new_v4().to_string(),
    )
    .await;
    assert_eq!(st, StatusCode::OK);

    // 1) A 用旧 baseRevision = 0 推送 -> ledger_changes 仍保留 B 的 rev_b，必须检测出 conflict 且 remote 非空。
    let t2 = ts(2026, 11, 20, 10, 5);
    let r_stale = push(
        &env,
        &a_auth,
        &a["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_a_0000000000000020",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            0,
            "put",
            t2,
            json!({"syncId": "s1", "priceCents": 7700, "type": "EXPENSE", "updatedAt": t2}),
        )],
    )
    .await;
    assert_eq!(r_stale["items"][0]["status"], "conflict");
    assert_eq!(r_stale["items"][0]["remoteRevision"], rev_b);
    assert_eq!(r_stale["items"][0]["remote"]["payload"]["priceCents"], 6600);

    // 2) A 带着已知最新版本 rev_b 推送 -> 应该顺利写入成功（避免假冲突）。
    let r_ok = push(
        &env,
        &a_auth,
        &a["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_a_0000000000000021",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            rev_b,
            "put",
            t2 + 1000,
            json!({"syncId": "s1", "priceCents": 7700, "type": "EXPENSE", "updatedAt": t2 + 1000}),
        )],
    )
    .await;
    assert_eq!(r_ok["items"][0]["status"], "ok");

    env.cleanup().await;
}

#[tokio::test]
async fn shared_ledger_delete_vs_edit_and_restore() {
    let env = TestEnv::new().await;
    let (_, _, a) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "A 手机"})),
        )
        .await;
    let (_, _, b) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "B 平板"})),
        )
        .await;

    let a_auth = format!("Bearer {}", a["token"].as_str().unwrap());
    let b_auth = format!("Bearer {}", b["token"].as_str().unwrap());
    let epoch = Uuid::parse_str(a["epoch"].as_str().unwrap()).unwrap();
    let shared_ledger = a["deviceId"].as_str().unwrap().to_string();

    let t1 = ts(2026, 11, 20, 10, 0);
    let r_a = push(
        &env,
        &a_auth,
        &a["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_a_0000000000000030",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            0,
            "put",
            t1,
            json!({"syncId": "s1", "priceCents": 3000, "type": "EXPENSE", "updatedAt": t1}),
        )],
    )
    .await;
    let rev1 = r_a["items"][0]["revision"].as_i64().unwrap();

    // B 删除 bill:s1
    let t2 = ts(2026, 11, 20, 10, 2);
    let r_b_del = push(
        &env,
        &b_auth,
        &b["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_b_0000000000000030",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            rev1,
            "delete",
            t2,
            json!({"syncId": "s1"}),
        )],
    )
    .await;
    let rev2 = r_b_del["items"][0]["revision"].as_i64().unwrap();

    // A 带着 rev2 发普通 put -> remote_deleted 冲突；改发 restore -> 复活成功。
    let t3 = ts(2026, 11, 20, 10, 5);
    let r_a_put = push(
        &env,
        &a_auth,
        &a["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_a_0000000000000031",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            rev2,
            "put",
            t3,
            json!({"syncId": "s1", "priceCents": 3500, "type": "EXPENSE", "updatedAt": t3}),
        )],
    )
    .await;
    assert_eq!(r_a_put["items"][0]["status"], "conflict");
    assert_eq!(r_a_put["items"][0]["error"], "remote_deleted");

    let r_a_restore = push(
        &env,
        &a_auth,
        &a["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_a_0000000000000032",
            epoch,
            &shared_ledger,
            "bill:s1",
            "bill",
            rev2,
            "restore",
            t3 + 1000,
            json!({"syncId": "s1", "priceCents": 3500, "type": "EXPENSE", "updatedAt": t3 + 1000}),
        )],
    )
    .await;
    assert_eq!(r_a_restore["items"][0]["status"], "ok");
    assert!(r_a_restore["items"][0]["snapshot"]["deletedAt"].is_null());

    // 同时幂等 delete：A/B 再删除同一已删条目时，不会报冲突。
    let r_del_again = push(
        &env,
        &a_auth,
        &a["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_a_0000000000000033",
            epoch,
            &shared_ledger,
            "bill:s99",
            "bill",
            0,
            "delete",
            t3,
            json!({"syncId": "s99"}),
        )],
    )
    .await;
    assert_eq!(r_del_again["items"][0]["status"], "ok");
    let r_b_del_again = push(
        &env,
        &b_auth,
        &b["spaceId"],
        epoch,
        &shared_ledger,
        vec![push_item(
            "op_b_0000000000000033",
            epoch,
            &shared_ledger,
            "bill:s99",
            "bill",
            0,
            "delete",
            t3,
            json!({"syncId": "s99"}),
        )],
    )
    .await;
    assert_eq!(r_b_del_again["items"][0]["status"], "ok");

    env.cleanup().await;
}

#[tokio::test]
async fn shared_base_backup_enforces_space_isolation() {
    let env = TestEnv::new().await;
    let (_, _, a) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "A 手机"})),
        )
        .await;
    let a_auth = format!("Bearer {}", a["token"].as_str().unwrap());

    // 同空间内不存在的设备 UUID -> 404
    let (st, _, _) = env
        .json_req(
            Method::GET,
            &format!("/v1/ledger/shared/base-backup?ledgerId={}", Uuid::new_v4()),
            &[("authorization", &a_auth)],
            None,
        )
        .await;
    assert_eq!(st, StatusCode::NOT_FOUND);

    // 另一条 TestEnv 的设备/空间完全隔离；同一实例下任意非本空间 uuid 也返回 404
    let a_id = Uuid::parse_str(a["deviceId"].as_str().unwrap()).unwrap();
    let other_space = Uuid::new_v4();
    let other_epoch = Uuid::new_v4();
    sqlx::query("INSERT INTO sync_spaces(id, epoch, name) VALUES ($1,$2,'其他家庭')")
        .bind(other_space)
        .bind(other_epoch)
        .execute(&env.pool)
        .await
        .unwrap();
    let other_dev = Uuid::new_v4();
    sqlx::query("INSERT INTO devices(space_id, id, name, token_hash) VALUES ($1,$2,'外人',$3)")
        .bind(other_space)
        .bind(other_dev)
        .bind(sha256_bytes(b"other-token-secret"))
        .execute(&env.pool)
        .await
        .unwrap();
    assert_ne!(a_id, other_dev);

    let (st, _, _) = env
        .json_req(
            Method::GET,
            &format!("/v1/ledger/shared/base-backup?ledgerId={}", other_dev),
            &[("authorization", &a_auth)],
            None,
        )
        .await;
    assert_eq!(st, StatusCode::NOT_FOUND);

    env.cleanup().await;
}

#[tokio::test]
async fn host_detects_shared_peer_and_clears_on_leave() {
    let env = TestEnv::new().await;
    let (_, _, a) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "小米14手机"})),
        )
        .await;
    let (_, _, b) = env
        .json_req(
            Method::POST,
            "/v1/pair",
            &[],
            Some(json!({"code": env.state.pairing.issue(None), "deviceName": "小米平板8Pro"})),
        )
        .await;

    let a_auth = format!("Bearer {}", a["token"].as_str().unwrap());
    let b_auth = format!("Bearer {}", b["token"].as_str().unwrap());
    let epoch = Uuid::parse_str(a["epoch"].as_str().unwrap()).unwrap();
    let shared_ledger = a["deviceId"].as_str().unwrap().to_string();

    // 初始双方均为独立账本 -> sharedPeers 为空。
    let (st, _, initial_host) = env
        .json_req(
            Method::GET,
            "/v1/ledger/shared/sources",
            &[("authorization", &a_auth)],
            None,
        )
        .await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(initial_host["sharedPeers"].as_array().unwrap().len(), 0);

    // 成员 B 加入 A 的共享账本并确认同步游标（ack）。
    let (st, _, ack_res) = env
        .json_req(
            Method::POST,
            &format!("/v1/ledger/ack?ledgerId={}", shared_ledger),
            &[("authorization", &b_auth)],
            Some(json!({"throughRevision": 0, "epoch": epoch})),
        )
        .await;
    assert_eq!(st, StatusCode::OK, "ack failed: {}", ack_res);

    // 主账本 A 立刻可以识别正在共用的平板 B。
    let (st, _, after_join) = env
        .json_req(
            Method::GET,
            "/v1/ledger/shared/sources",
            &[("authorization", &a_auth)],
            None,
        )
        .await;
    assert_eq!(st, StatusCode::OK);
    let peers = after_join["sharedPeers"].as_array().unwrap();
    assert_eq!(peers.len(), 1);
    assert_eq!(peers[0]["deviceId"], b["deviceId"]);
    assert_eq!(peers[0]["deviceName"], "小米平板8Pro");
    assert!(peers[0]["lastSyncAt"].as_str().is_some());

    // 成员 B 调用退出共享接口（幂等）。
    let (st, _, leave_res) = env
        .json_req(
            Method::POST,
            &format!("/v1/ledger/shared/leave?ledgerId={}", shared_ledger),
            &[("authorization", &b_auth)],
            Some(json!({})),
        )
        .await;
    assert_eq!(st, StatusCode::OK, "leave failed: {}", leave_res);
    assert_eq!(leave_res["ok"], true);
    assert_eq!(leave_res["removed"], true);

    // 主账本 A 的 sharedPeers 自动清空。
    let (st, _, after_leave) = env
        .json_req(
            Method::GET,
            "/v1/ledger/shared/sources",
            &[("authorization", &a_auth)],
            None,
        )
        .await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(after_leave["sharedPeers"].as_array().unwrap().len(), 0);

    env.cleanup().await;
}
