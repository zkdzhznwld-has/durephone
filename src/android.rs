//! Only Java code on the phone holds these local management methods.
use super::room::{launch, Shared};
use jni::{
    objects::{JByteArray, JClass, JString},
    sys::{jint, jstring},
    JNIEnv,
};
use std::sync::Mutex;
static ROOM: Mutex<Option<Shared>> = Mutex::new(None);
fn output(e: JNIEnv, s: String) -> jstring {
    e.new_string(s)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}
#[no_mangle]
pub extern "system" fn Java_org_durephone_mobile_Core_open(
    mut e: JNIEnv,
    _: JClass,
    ip: JString,
    name: JString,
) -> jstring {
    let res = (|| {
        let addr: String = e.get_string(&ip).ok()?.into();
        let title: String = e.get_string(&name).ok()?.into();
        let mut g = ROOM.lock().ok()?;
        if g.is_some() {
            return None;
        }
        let (invite, room) = launch(addr.parse().ok()?, &title).ok()?;
        *g = Some(room);
        Some(invite)
    })();
    output(e, res.unwrap_or_default())
}
#[no_mangle]
pub extern "system" fn Java_org_durephone_mobile_Core_stop(_: JNIEnv, _: JClass) {
    if let Some(s) = ROOM.lock().unwrap().take() {
        s.lock().unwrap().close();
    }
}
#[no_mangle]
pub extern "system" fn Java_org_durephone_mobile_Core_members(e: JNIEnv, _: JClass) -> jstring {
    let text = ROOM
        .lock()
        .unwrap()
        .as_ref()
        .map(|s| s.lock().unwrap().list().to_string())
        .unwrap_or_default();
    output(e, text)
}
#[no_mangle]
pub extern "system" fn Java_org_durephone_mobile_Core_permit(
    _: JNIEnv,
    _: JClass,
    id: jint,
    role: jint,
) {
    if let Some(s) = ROOM.lock().unwrap().as_ref() {
        s.lock().unwrap().set_role(id as u32, role as u8)
    }
}
#[no_mangle]
pub extern "system" fn Java_org_durephone_mobile_Core_frame(
    e: JNIEnv,
    _: JClass,
    data: JByteArray,
) {
    if let Some(s) = ROOM.lock().unwrap().as_ref() {
        s.lock()
            .unwrap()
            .put_image(e.convert_byte_array(&data).unwrap_or_default())
    }
}
#[no_mangle]
pub extern "system" fn Java_org_durephone_mobile_Core_keep(_: JNIEnv, _: JClass) {
    if let Some(s) = ROOM.lock().unwrap().as_ref() {
        s.lock().unwrap().refresh_visible();
    }
}
#[no_mangle]
pub extern "system" fn Java_org_durephone_mobile_Core_input(e: JNIEnv, _: JClass) -> jstring {
    let text = ROOM
        .lock()
        .unwrap()
        .as_ref()
        .and_then(|s| s.lock().unwrap().take_event())
        .map(|x| serde_json::to_string(&x).unwrap())
        .unwrap_or_default();
    output(e, text)
}
