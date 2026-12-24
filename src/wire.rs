//! Length-prefixed messages carried by the Noise protocol. No cleartext fallback.
use base64::{engine::general_purpose::URL_SAFE_NO_PAD as B64, Engine};
use std::{
    io::{self, Read, Write},
    net::{SocketAddr, TcpStream},
    time::Duration,
};
const MODE: &str = "Noise_NNpsk0_25519_ChaChaPoly_BLAKE2s";
const CHUNK: usize = 60000;
pub const MAX: usize = 1_000_000;
pub fn invalid() -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, "invalid packet")
}
pub fn secret() -> [u8; 32] {
    let mut key = [0; 32];
    getrandom::fill(&mut key).expect("OS random source");
    key
}
pub fn encode(key: &[u8]) -> String {
    B64.encode(key)
}
fn packet(s: &mut TcpStream) -> io::Result<Vec<u8>> {
    let mut len = [0; 2];
    s.read_exact(&mut len)?;
    let mut p = vec![0; u16::from_be_bytes(len) as usize];
    s.read_exact(&mut p)?;
    Ok(p)
}
fn send(s: &mut TcpStream, p: &[u8]) -> io::Result<()> {
    s.write_all(&(p.len() as u16).to_be_bytes())?;
    s.write_all(p)
}
pub struct Link {
    socket: TcpStream,
    cipher: snow::TransportState,
}
impl Link {
    pub fn join(invite: &str) -> io::Result<Self> {
        let (addr, pin) = invite.trim().split_once('/').ok_or_else(invalid)?;
        let addr: SocketAddr = addr.parse().map_err(|_| invalid())?;
        if !matches!(addr.ip(),std::net::IpAddr::V4(ip) if ip.is_private()||ip.is_loopback()) {
            return Err(invalid());
        }
        let key: [u8; 32] = B64
            .decode(pin)
            .map_err(|_| invalid())?
            .try_into()
            .map_err(|_| invalid())?;
        Self::new(
            TcpStream::connect_timeout(&addr, Duration::from_secs(4))?,
            &key,
            true,
        )
    }
    pub(crate) fn new(mut s: TcpStream, key: &[u8; 32], client: bool) -> io::Result<Self> {
        // Accepted sockets can inherit the listener's non-blocking mode on Windows.
        s.set_nonblocking(false)?;
        s.set_nodelay(true)?;
        s.set_write_timeout(Some(Duration::from_secs(4)))?;
        s.set_read_timeout(Some(Duration::from_secs(6)))?;
        let b = snow::Builder::new(MODE.parse().map_err(|_| invalid())?)
            .psk(0, key)
            .map_err(|_| invalid())?;
        let mut hs = if client {
            b.build_initiator()
        } else {
            b.build_responder()
        }
        .map_err(|_| invalid())?;
        let mut scratch = vec![0; 65535];
        for write in [client, !client] {
            if write {
                let n = hs.write_message(&[], &mut scratch).map_err(|_| invalid())?;
                send(&mut s, &scratch[..n])?
            } else {
                let p = packet(&mut s)?;
                if p.len() > 256 || hs.read_message(&p, &mut scratch).map_err(|_| invalid())? != 0 {
                    return Err(invalid());
                }
            }
        }
        Ok(Self {
            socket: s,
            cipher: hs.into_transport_mode().map_err(|_| invalid())?,
        })
    }
    pub fn put(&mut self, bytes: &[u8]) -> io::Result<()> {
        if bytes.len() > MAX {
            return Err(invalid());
        }
        let mut buf = vec![0; CHUNK + 32];
        let mut payload = Vec::with_capacity(bytes.len() + 4);
        payload.extend((bytes.len() as u32).to_be_bytes());
        payload.extend(bytes);
        for part in payload.chunks(CHUNK) {
            let n = self
                .cipher
                .write_message(part, &mut buf)
                .map_err(|_| invalid())?;
            send(&mut self.socket, &buf[..n])?;
        }
        Ok(())
    }
    pub fn get(&mut self, limit: usize) -> io::Result<Vec<u8>> {
        let mut data = vec![];
        let mut buf = vec![0; 65535];
        let mut expected = 4;
        while data.len() < expected {
            let p = packet(&mut self.socket)?;
            let n = self
                .cipher
                .read_message(&p, &mut buf)
                .map_err(|_| invalid())?;
            if n == 0 {
                return Err(invalid());
            }
            if data.is_empty() {
                if n < 4 {
                    return Err(invalid());
                }
                let len = u32::from_be_bytes(buf[0..4].try_into().unwrap()) as usize;
                if len > limit.min(MAX) {
                    return Err(invalid());
                }
                expected = len + 4;
            }
            data.extend_from_slice(&buf[..n]);
            if data.len() > expected {
                return Err(invalid());
            }
        }
        Ok(data.split_off(4))
    }
}
