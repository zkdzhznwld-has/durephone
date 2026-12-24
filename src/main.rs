#[cfg(not(target_os = "android"))]
fn main() {
    desktop::start()
}
#[cfg(target_os = "android")]
fn main() {}
#[cfg(not(target_os = "android"))]
mod desktop {
    use durephone::{
        room::valid_name,
        wire::{self, Link},
    };
    use std::{io, process::Command, time::Instant};
    use tiny_http::{Header, Method, Request, Response, Server};
    const UI: &str = include_str!("../web/index.html");
    fn reply(r: Request, status: u16, kind: &str, data: Vec<u8>) {
        let mut res = Response::from_data(data).with_status_code(status);
        for(n,v)in [("Content-Type",kind),("Cache-Control","no-store"),("X-Frame-Options","DENY"),
 ("Referrer-Policy","no-referrer"),("X-Content-Type-Options","nosniff"),
 ("Content-Security-Policy","default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src blob:; form-action 'none'; frame-ancestors 'none'; base-uri 'none'")]{
 res.add_header(Header::from_bytes(n,v).unwrap())
 }
        let _ = r.respond(res);
    }
    fn work(link: &mut Option<Link>, route: &str, body: &[u8]) -> io::Result<Vec<u8>> {
        if route == "/leave" {
            *link = None;
            return Ok(b"{}".to_vec());
        }
        if route == "/join" {
            *link = None;
            let form: serde_json::Value =
                serde_json::from_slice(body).map_err(|_| wire::invalid())?;
            let name = form["name"]
                .as_str()
                .filter(|v| valid_name(v))
                .ok_or_else(wire::invalid)?;
            let mut c = Link::join(form["invite"].as_str().ok_or_else(wire::invalid)?)?;
            c.put(name.as_bytes())?;
            if c.get(4)?.len() != 4 {
                return Err(wire::invalid());
            }
            *link = Some(c);
            return Ok(b"{}".to_vec());
        }
        let c = link.as_mut().ok_or_else(wire::invalid)?;
        let value: serde_json::Value = serde_json::from_slice(body).map_err(|_| wire::invalid())?;
        let op = value["op"].as_str().ok_or_else(wire::invalid)?;
        if !matches!(
            (route, op),
            ("/frame", "frame") | ("/rpc", "state" | "give" | "take" | "touch")
        ) {
            return Err(wire::invalid());
        }
        c.put(body)?;
        c.get(wire::MAX)
    }
    pub fn start() {
        let server = Server::http("127.0.0.1:0").expect("Cannot open loopback");
        let host = server.server_addr().to_string();
        let origin = format!("http://{host}");
        let token = wire::encode(&wire::secret());
        let url = format!("{origin}/#{token}");
        println!("DurePhone • 이 창을 닫으면 접속이 종료됩니다.\n{url}");
        if !std::env::args().any(|s| s == "--no-open") {
            #[cfg(windows)]
            let _ = Command::new("rundll32.exe")
                .arg("url.dll,FileProtocolHandler")
                .arg(&url)
                .spawn();
            #[cfg(target_os = "linux")]
            let _ = Command::new("xdg-open").arg(&url).spawn();
            #[cfg(target_os = "macos")]
            let _ = Command::new("open").arg(&url).spawn();
        }
        let mut link = None;
        let mut last = Instant::now();
        loop {
            if last.elapsed().as_secs() > 6 {
                link = None
            }
            let Ok(Some(mut r)) = server.recv_timeout(std::time::Duration::from_millis(500)) else {
                continue;
            };
            let check = |name: &'static str, val: &str| {
                r.headers()
                    .iter()
                    .any(|h| h.field.equiv(name) && h.value.as_str() == val)
            };
            if !check("Host", &host) {
                reply(r, 403, "text/plain", vec![]);
                continue;
            }
            if r.method() == &Method::Get && r.url() == "/" {
                reply(r, 200, "text/html; charset=utf-8", UI.as_bytes().to_vec());
                continue;
            }
            if r.method() != &Method::Post
                || !check("Origin", &origin)
                || !check("X-Dure", &token)
                || r.body_length().is_none_or(|n| n > 512)
            {
                reply(r, 403, "text/plain", vec![]);
                continue;
            }
            let mut body = Vec::new();
            if r.as_reader().read_to_end(&mut body).is_err() {
                continue;
            }
            let route = r.url().to_owned();
            last = Instant::now();
            match work(&mut link, &route, &body) {
                Ok(data) => reply(
                    r,
                    200,
                    if route == "/frame" {
                        "image/jpeg"
                    } else {
                        "application/json"
                    },
                    data,
                ),
                Err(_) => {
                    link = None;
                    reply(r, 409, "text/plain", vec![])
                }
            }
        }
    }
}
