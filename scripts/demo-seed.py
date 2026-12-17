#!/usr/bin/env python3
"""
DEMO ONLY: creates demo people through the real API (never run against production).
  python3 scripts/demo-seed.py http://localhost:8088 admin@hmd.test 'Admin-Password' 'Demo-Pass-123'
Creates a manager for both demo halls, three artisans, and a student with a room. All use the given demo password.
Needs the demo hostels (FLYWAY_LOCATIONS includes classpath:db/demo).
"""
import json
import sys
import urllib.error
import urllib.request

base, admin_email, admin_pw, demo_pw = sys.argv[1:5]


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
cats = {c["name"]: c["id"] for c in call("GET", "/api/categories", token=admin)}
roles = {r["name"]: r["id"] for r in call("GET", "/api/admin/roles", token=admin)}

call("POST", "/api/admin/managers", {"email": "manager@hmd.test", "fullName": "Efua Owusu", "password": demo_pw,
                                     "hostelIds": list(hostels.values())}, admin)
for email, name, phone, trades in [
    ("electrician@hmd.test", "Kojo Mensah", "0241112222", ["Electrical", "Appliances"]),
    ("plumber@hmd.test", "Yaw Boateng", "0203334444", ["Plumbing"]),
    ("carpenter@hmd.test", "Abena Asare", "0275556666", ["Carpentry", "Masonry"]),
]:
    call("POST", "/api/admin/artisans", {"email": email, "fullName": name, "password": demo_pw, "phone": phone,
                                         "categoryIds": [cats[t] for t in trades]}, admin)

call("POST", "/api/admin/users", {"email": "student@st.knust.edu.gh", "fullName": "Ama Serwaa", "password": demo_pw,
                                  "roleIds": [roles["RESIDENT"]]}, admin)
student = call("POST", "/api/auth/login", {"email": "student@st.knust.edu.gh", "password": demo_pw})["accessToken"]
room = next(r for r in call("GET", f"/api/hostels/{hostels['Asante Hall']}/rooms", token=student) if r["roomNo"] == "A05")
call("PUT", "/api/residents/me", {"roomId": room["id"], "phone": "0249998888", "noticeAccepted": True}, student)
print("Demo people ready: manager@hmd.test, electrician@hmd.test, plumber@hmd.test, carpenter@hmd.test, student@st.knust.edu.gh")
