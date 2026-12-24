use durephone::{room::launch, wire::Link};
use serde_json::{json, Value};
use std::{net::Ipv4Addr, time::Duration};
fn join(invitation: &str, name: &str) -> (Link, u32) {
    let mut c = Link::join(invitation).unwrap();
    c.put(name.as_bytes()).unwrap();
    let id = u32::from_be_bytes(c.get(4).unwrap().try_into().unwrap());
    (c, id)
}
fn op(c: &mut Link, req: Value) -> Vec<u8> {
    c.put(req.to_string().as_bytes()).unwrap();
    c.get(900000).unwrap()
}
fn state(c: &mut Link, cmd: &str) -> Value {
    serde_json::from_slice(&op(c, json!({"op":cmd}))).unwrap()
}
#[test]
fn network_handover() {
    let (inv, host) = launch(Ipv4Addr::LOCALHOST, "Team").unwrap();
    let (mut a, ai) = join(&inv, "운영");
    let (mut b, bi) = join(&inv, "포장");
    let (mut c, ci) = join(&inv, "시청");
    let jpeg = vec![42; 200000];
    {
        let mut r = host.lock().unwrap();
        r.put_image(jpeg.clone());
        r.set_role(ai, 2);
        r.set_role(bi, 2);
    }
    assert!(op(&mut c, json!({"op":"frame"})).is_empty());
    host.lock().unwrap().set_role(ci, 1);
    assert_eq!(op(&mut c, json!({"op":"frame"})), jpeg);
    assert_eq!(state(&mut c, "take")["ok"], false);
    assert_eq!(state(&mut a, "take")["ok"], true);
    assert_eq!(state(&mut b, "take")["ok"], false);
    assert_eq!(state(&mut a, "give")["ok"], true);
    assert_eq!(state(&mut b, "take")["ok"], true);
    let s = state(&mut b, "state")["room"]["seq"].clone();
    op(
        &mut b,
        json!({"op":"touch","points":[80,10,80,10,70],"seq":s}),
    );
    assert_eq!(
        host.lock().unwrap().take_event(),
        Some([80, 10, 80, 10, 70])
    );
    drop(b);
    for _ in 0..60 {
        if host.lock().unwrap().driver.is_none() {
            break;
        }
        std::thread::sleep(Duration::from_millis(10))
    }
    assert_eq!(host.lock().unwrap().driver, None);
    host.lock().unwrap().close();
    let _ = a.put(br#"{"op":"state"}"#);
    assert!(a.get(2048).is_err());
}
#[test]
fn wrong_invite_fails() {
    let (inv, host) = launch(Ipv4Addr::LOCALHOST, "Example").unwrap();
    let (addr, _) = inv.split_once('/').unwrap();
    let different = format!(
        "{addr}/{}",
        durephone::wire::encode(&durephone::wire::secret())
    );
    assert!(Link::join(&different).is_err());
    assert!(host.lock().unwrap().members.is_empty());
    host.lock().unwrap().close();
}
