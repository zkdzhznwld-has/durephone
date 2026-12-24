//! Each connection owns one membership. Only the local phone can grant roles.
use crate::wire::{encode, invalid, secret, Link, MAX};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::{
    collections::BTreeMap,
    io,
    net::{Ipv4Addr, TcpListener, TcpStream},
    sync::{
        atomic::{AtomicUsize, Ordering},
        Arc, Mutex,
    },
    thread,
    time::{Duration, Instant},
};
const TTL: Duration = Duration::from_secs(900);
#[derive(Serialize)]
pub struct Peer {
    pub id: u32,
    pub name: String,
    pub role: u8,
    #[serde(skip)]
    joined: Instant,
}
#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Request {
    pub op: String,
    #[serde(default)]
    pub points: Option<[u32; 5]>,
    #[serde(default)]
    pub seq: u64,
}
#[derive(Default)]
pub struct Room {
    pub name: String,
    pub live: bool,
    pub members: BTreeMap<u32, Peer>,
    pub driver: Option<u32>,
    lease: Option<Instant>,
    image: Vec<u8>,
    seq: u64,
    latest: Option<Instant>,
    event: Option<(u32, [u32; 5], Instant)>,
}
impl Room {
    fn expire(&mut self) {
        if self.lease.is_some_and(|t| t.elapsed() >= TTL) {
            self.release()
        }
        self.members
            .retain(|_, p| p.role != 0 || p.joined.elapsed() < Duration::from_secs(90));
    }
    pub fn release(&mut self) {
        self.driver = None;
        self.lease = None;
        self.event = None;
    }
    pub fn set_role(&mut self, id: u32, role: u8) {
        self.expire();
        if self.driver == Some(id) {
            self.release()
        }
        if role == 0 {
            self.members.remove(&id);
        } else if role <= 2 {
            if let Some(p) = self.members.get_mut(&id) {
                p.role = role
            }
        }
    }
    pub fn close(&mut self) {
        self.live = false;
        self.release();
        self.members.clear();
        self.clear_image()
    }
    pub fn clear_image(&mut self) {
        self.image.clear();
        self.latest = None;
        self.event = None;
        self.seq += 1;
    }
    pub fn put_image(&mut self, b: Vec<u8>) {
        if self.live && !b.is_empty() && b.len() <= MAX {
            self.image = b;
            self.latest = Some(Instant::now());
            self.seq += 1;
        } else {
            self.clear_image();
        }
    }
    pub fn take_event(&mut self) -> Option<[u32; 5]> {
        self.expire();
        let (id, pts, at) = self.event.take()?;
        (self.driver == Some(id) && self.live && at.elapsed() < Duration::from_millis(500))
            .then_some(pts)
    }
    pub fn refresh_visible(&mut self) {
        if self.live && !self.image.is_empty() {
            self.latest = Some(Instant::now());
        }
    }
    fn visible(&self) -> bool {
        self.latest
            .is_some_and(|t| t.elapsed() < Duration::from_millis(1500))
    }
    pub fn list(&mut self) -> Value {
        self.expire();
        json!({"people":self.members.values().collect::<Vec<_>>(),"driver":self.driver,"live":self.live})
    }
    fn register(&mut self, name: &str) -> io::Result<u32> {
        self.expire();
        if !self.live || self.members.len() >= 3 || !valid_name(name) {
            return Err(invalid());
        }
        let mut id = 0;
        while id == 0 || self.members.contains_key(&id) {
            id = u32::from_le_bytes(secret()[..4].try_into().unwrap()) % 900000 + 100000;
        }
        self.members.insert(
            id,
            Peer {
                id,
                name: name.into(),
                role: 0,
                joined: Instant::now(),
            },
        );
        Ok(id)
    }
    fn handle(&mut self, id: u32, r: Request) -> io::Result<Vec<u8>> {
        self.expire();
        let role = self.members.get(&id).ok_or_else(invalid)?.role;
        if !self.live {
            return Err(invalid());
        }
        if r.op == "frame" {
            return Ok(if role > 0 && self.visible() && r.seq != self.seq {
                self.image.clone()
            } else {
                vec![]
            });
        }
        let mut ok = true;
        match r.op.as_str() {
            "state" => {}
            "take" if role == 2 && self.driver.is_none() => {
                self.driver = Some(id);
                self.lease = Some(Instant::now());
            }
            "give" if self.driver == Some(id) => self.release(),
            "touch"
                if self.driver == Some(id)
                    && role == 2
                    && self.visible()
                    && self.event.is_none() =>
            {
                let pos = r.points.ok_or_else(invalid)?;
                if pos[..4].iter().all(|x| *x <= 10000)
                    && (30..=1100).contains(&pos[4])
                    && r.seq > 0
                    && r.seq <= self.seq
                    && self.seq - r.seq <= 10
                {
                    self.event = Some((id, pos, Instant::now()));
                } else {
                    ok = false;
                }
            }
            _ => ok = false,
        }
        let acting = self
            .driver
            .and_then(|d| self.members.get(&d))
            .map(|p| p.name.as_str());
        let details = if role != 0 {
            json!({"team":self.name,"driver":acting,"mine":self.driver==Some(id),"seq":self.seq,"visible":self.visible(),"count":self.members.values().filter(|p|p.role>0).count(),"seconds":self.lease.map(|v|900u64.saturating_sub(v.elapsed().as_secs()))})
        } else {
            Value::Null
        };
        Ok(json!({"ok":ok,"id":id,"role":role,"room":details})
            .to_string()
            .into_bytes())
    }
}
pub fn valid_name(s: &str) -> bool {
    !s.trim().is_empty()
        && s.chars().count() <= 22
        && s.chars().all(|c| c.is_alphanumeric() || " _-.".contains(c))
}
pub type Shared = Arc<Mutex<Room>>;
fn serve(stream: TcpStream, key: [u8; 32], room: Shared) -> io::Result<()> {
    let mut link = Link::new(stream, &key, false)?;
    let raw = link.get(128)?;
    let name = std::str::from_utf8(&raw).map_err(|_| invalid())?;
    let id = room.lock().unwrap().register(name)?;
    let done = (|| -> io::Result<()> {
        link.put(&id.to_be_bytes())?;
        loop {
            let req: Request = serde_json::from_slice(&link.get(512)?).map_err(|_| invalid())?;
            let bytes = room.lock().unwrap().handle(id, req)?;
            link.put(&bytes)?;
        }
    })();
    room.lock().unwrap().set_role(id, 0);
    done
}
pub fn launch(address: Ipv4Addr, name: &str) -> io::Result<(String, Shared)> {
    if !(address.is_private() || address.is_loopback()) || !valid_name(name) {
        return Err(invalid());
    }
    let server = TcpListener::bind((address, 0))?;
    server.set_nonblocking(true)?;
    let key = secret();
    let invite = format!("{}/{}", server.local_addr()?, encode(&key));
    let shared = Arc::new(Mutex::new(Room {
        name: name.into(),
        live: true,
        ..Room::default()
    }));
    let owner = shared.clone();
    thread::spawn(move || {
        let active = Arc::new(AtomicUsize::new(0));
        while owner.lock().unwrap().live {
            match server.accept() {
                Ok((s, _)) if active.load(Ordering::Relaxed) < 9 => {
                    let a = active.clone();
                    let room = owner.clone();
                    a.fetch_add(1, Ordering::Relaxed);
                    thread::spawn(move || {
                        let _ = serve(s, key, room);
                        a.fetch_sub(1, Ordering::Relaxed);
                    });
                }
                _ => thread::sleep(Duration::from_millis(60)),
            }
        }
    });
    Ok((invite, shared))
}
#[cfg(test)]
mod tests {
    use super::*;
    fn request(state: &mut Room, id: u32, op: &str) -> Value {
        serde_json::from_slice(
            &state
                .handle(
                    id,
                    Request {
                        op: op.into(),
                        points: Some([10, 12, 20, 22, 64]),
                        seq: state.seq,
                    },
                )
                .unwrap(),
        )
        .unwrap()
    }
    #[test]
    fn no_implicit_trust() {
        let mut r = Room {
            live: true,
            ..Room::default()
        };
        let a = r.register("A").unwrap();
        r.put_image(vec![1, 2, 3]);
        assert!(request(&mut r, a, "state")["room"].is_null());
        for role in [0, 1] {
            if role == 1 {
                r.set_role(a, 1)
            }
            assert_eq!(request(&mut r, a, "take")["ok"], false);
            assert_eq!(request(&mut r, a, "touch")["ok"], false);
        }
        assert!(r.register("b").is_ok());
        assert!(r.register("c").is_ok());
        assert!(r.register("d").is_err());
    }
    #[test]
    fn turnover() {
        let mut r = Room {
            live: true,
            ..Room::default()
        };
        let a = r.register("A").unwrap();
        let b = r.register("B").unwrap();
        r.set_role(a, 2);
        r.set_role(b, 2);
        r.put_image(vec![1, 2]);
        assert_eq!(request(&mut r, a, "take")["ok"], true);
        assert_eq!(request(&mut r, b, "take")["ok"], false);
        assert_eq!(request(&mut r, a, "touch")["ok"], true);
        r.set_role(a, 1);
        assert!(r.take_event().is_none());
        assert!(r.driver.is_none());
        request(&mut r, b, "take");
        assert_eq!(r.driver, Some(b));
        r.lease = Some(Instant::now() - TTL);
        r.expire();
        assert!(r.driver.is_none());
        r.close();
        assert!(r.members.is_empty() && r.image.is_empty() && !r.live);
    }
}
