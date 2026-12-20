#!/usr/bin/env python3
"""
DEMO ONLY: one demo student in each hall, to see every hall's colours (never run against production).
  python3 scripts/demo-hall-students.py http://localhost:8088 admin@hmd.test 'Admin-Password' 'Demo-Pass-123'
Invented names; emails like unity.student@st.knust.edu.gh; room A01 in each hall. Safe to run twice.
"""
import json
import sys
import urllib.error
import urllib.request

base, admin_email, admin_pw, demo_pw = sys.argv[1:5]

# hall name -> (email local part, invented name, invented phone)
STUDENTS = {
    "Unity Hall": ("unity.student", "Kwesi Appiah", "0241000101"),
    "Queen Elizabeth II Hall": ("queens.student", "Adwoa Mensah", "0241000102"),
    "University Hall": ("university.student", "Yaw Darko", "0241000103"),
    "Republic Hall": ("republic.student", "Akua Boateng", "0241000104"),
    "Independence Hall": ("independence.student", "Kojo Asante", "0241000105"),
    "Africa Hall": ("africa.student", "Esi Owusu", "0241000106"),
}


def call(method, path, body=None, token=None):
    req = urllib.request.Request(base + path, method=method, data=None if body is None else json.dumps(body).encode())
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read()
            return json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        if e.code == 409:  # already exists: fine on a second run
            return None
        raise SystemExit(f"{method} {path} -> {e.code} {e.read().decode()[:300]}")


admin = call("POST", "/api/auth/login", {"email": admin_email, "password": admin_pw})["accessToken"]
hostels = {h["name"]: h["id"] for h in call("GET", "/api/hostels", token=admin)}
resident = next(r["id"] for r in call("GET", "/api/admin/roles", token=admin) if r["name"] == "RESIDENT")

for hall, (local, name, phone) in STUDENTS.items():
    email = f"{local}@st.knust.edu.gh"
    call("POST", "/api/admin/users", {"email": email, "fullName": name, "password": demo_pw, "roleIds": [resident]}, token=admin)
    token = call("POST", "/api/auth/login", {"email": email, "password": demo_pw})["accessToken"]
    room = next(r for r in call("GET", f"/api/hostels/{hostels[hall]}/rooms", token=token) if r["roomNo"] == "A01")
    call("PUT", "/api/residents/me", {"roomId": room["id"], "phone": phone, "noticeAccepted": True}, token=token)
    print(f"{hall}: {email}")
