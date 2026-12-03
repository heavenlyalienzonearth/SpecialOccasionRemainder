import os
import sys
from pathlib import Path

# Configure SQLite test DB before importing application modules
os.environ["DATABASE_URL"] = "sqlite:///./test_special_occasion.db"
os.environ["SECRET_KEY"] = "test-secret-key-for-pytest"

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import pytest
from fastapi.testclient import TestClient

from database import Base, engine
from main import app


@pytest.fixture(autouse=True)
def reset_database():
    Base.metadata.drop_all(bind=engine)
    Base.metadata.create_all(bind=engine)
    yield
    Base.metadata.drop_all(bind=engine)


@pytest.fixture
def client():
    with TestClient(app) as test_client:
        yield test_client


def test_register_login_and_forgot_password(client):
    reg_res = client.post(
        "/register",
        json={"name": "Alice", "email": "alice@example.com", "password": "password123"},
    )
    assert reg_res.status_code == 201
    user_data = reg_res.json()
    assert user_data["name"] == "Alice"
    assert user_data["email"] == "alice@example.com"
    assert "hashed_password" not in user_data

    dup_res = client.post(
        "/register",
        json={"name": "Alice", "email": "alice@example.com", "password": "password123"},
    )
    assert dup_res.status_code == 409

    login_res = client.post(
        "/login",
        json={"email": "alice@example.com", "password": "password123"},
    )
    assert login_res.status_code == 200
    token_data = login_res.json()
    assert token_data["token_type"] == "bearer"
    assert token_data["access_token"]
    assert token_data["user"]["name"] == "Alice"

    bad_login = client.post(
        "/login",
        json={"email": "alice@example.com", "password": "wrongpassword"},
    )
    assert bad_login.status_code == 401

    forgot_res = client.post("/forgot-password", json={"email": "alice@example.com"})
    assert forgot_res.status_code == 200
    assert "message" in forgot_res.json()


def test_events_create_and_sorted_list_per_user(client):
    # Register two users to verify user isolation
    client.post("/register", json={"name": "Alice", "email": "alice@example.com", "password": "password123"})
    client.post("/register", json={"name": "Bob", "email": "bob@example.com", "password": "password123"})

    alice_token = client.post(
        "/login", json={"email": "alice@example.com", "password": "password123"}
    ).json()["access_token"]
    bob_token = client.post(
        "/login", json={"email": "bob@example.com", "password": "password123"}
    ).json()["access_token"]

    alice_headers = {"Authorization": f"Bearer {alice_token}"}
    bob_headers = {"Authorization": f"Bearer {bob_token}"}

    # Unauthenticated request should fail
    assert client.get("/events").status_code == 401

    # Create events out of alphabetical order for Alice
    for title, category, dt in [
        ("Zoe's Birthday", "Birthday", "2026-12-01"),
        ("Anniversary", "Anniversary", "2026-06-15"),
        ("Mom's Birthday", "Birthday", "2026-03-20"),
    ]:
        res = client.post(
            "/events",
            headers=alice_headers,
            json={
                "title": title,
                "description": f"Celebrate {title}",
                "event_date": dt,
                "category": category,
            },
        )
        assert res.status_code == 201

    # Create an event for Bob
    bob_res = client.post(
        "/events",
        headers=bob_headers,
        json={
            "title": "Bob's Graduation",
            "description": "Party",
            "event_date": "2026-05-10",
            "category": "Other",
            "photo_base64": "dGVzdC1pbWFnZQ==",
        },
    )
    assert bob_res.status_code == 201
    assert bob_res.json()["photo_base64"] == "dGVzdC1pbWFnZQ=="

    # Both Alice and Bob should see all 4 shared events, sorted alphabetically by title
    alice_events = client.get("/events", headers=alice_headers)
    assert alice_events.status_code == 200
    events_list = alice_events.json()
    titles = [e["title"] for e in events_list]
    assert titles == ["Anniversary", "Bob's Graduation", "Mom's Birthday", "Zoe's Birthday"]

    bob_events = client.get("/events", headers=bob_headers)
    assert bob_events.status_code == 200
    assert [e["title"] for e in bob_events.json()] == titles

    # Update an existing event for Alice
    target_id = events_list[0]["id"]
    update_res = client.put(
        f"/events/{target_id}",
        headers=alice_headers,
        json={
            "title": "Wedding Anniversary",
            "description": "Updated note",
            "event_date": "2026-06-16",
            "category": "Anniversary",
        },
    )
    assert update_res.status_code == 200
    assert update_res.json()["title"] == "Wedding Anniversary"
    assert update_res.json()["description"] == "Updated note"

    # Bob cannot update Alice's event
    forbidden_res = client.put(
        f"/events/{target_id}",
        headers=bob_headers,
        json={
            "title": "Hacked",
            "description": "No",
            "event_date": "2026-06-16",
            "category": "Other",
        },
    )
    assert forbidden_res.status_code == 404


def test_locations_deduplication_date_filter_and_multi_user(client):
    client.post("/register", json={"name": "Alice", "email": "alice@example.com", "password": "password123"})
    client.post("/register", json={"name": "Bob", "email": "bob@example.com", "password": "password123"})

    alice_token = client.post(
        "/login", json={"email": "alice@example.com", "password": "password123"}
    ).json()["access_token"]
    bob_token = client.post(
        "/login", json={"email": "bob@example.com", "password": "password123"}
    ).json()["access_token"]

    alice_headers = {"Authorization": f"Bearer {alice_token}"}
    bob_headers = {"Authorization": f"Bearer {bob_token}"}

    # 1. First location for Alice
    res1 = client.post(
        "/locations",
        headers=alice_headers,
        json={
            "latitude": 12.971601,
            "longitude": 77.594601,
            "place_name": "MG Road, Bengaluru",
            "recorded_at": "2026-12-03T10:00:00",
        },
    )
    assert res1.status_code == 200
    assert res1.json()["inserted"] is True

    # 2. Static duplicate check (same rounded coordinates -> do NOT insert)
    res2 = client.post(
        "/locations",
        headers=alice_headers,
        json={
            "latitude": 12.971604,
            "longitude": 77.594603,
            "place_name": "MG Road, Bengaluru",
            "recorded_at": "2026-12-03T10:02:00",
        },
    )
    assert res2.status_code == 200
    assert res2.json()["inserted"] is False

    # 3. Alice moves to a new location on same date
    res3 = client.post(
        "/locations",
        headers=alice_headers,
        json={
            "latitude": 12.935200,
            "longitude": 77.624500,
            "place_name": "Koramangala, Bengaluru",
            "recorded_at": "2026-12-03T10:04:00",
        },
    )
    assert res3.status_code == 200
    assert res3.json()["inserted"] is True

    # 4. Bob records same coordinates as Alice -> allowed for Bob (multi-user isolated)
    bob_res = client.post(
        "/locations",
        headers=bob_headers,
        json={
            "latitude": 12.971601,
            "longitude": 77.594601,
            "place_name": "MG Road, Bengaluru",
            "recorded_at": "2026-12-03T10:05:00",
        },
    )
    assert bob_res.status_code == 200
    assert bob_res.json()["inserted"] is True

    # 5. Date filtering returns Alice's 2 unique locations in chronological order
    alice_list = client.get("/locations?date=2026-12-03", headers=alice_headers)
    assert alice_list.status_code == 200
    places = [loc["place_name"] for loc in alice_list.json()]
    assert places == ["MG Road, Bengaluru", "Koramangala, Bengaluru"]

    # 6. Different date returns empty list
    empty_list = client.get("/locations?date=2026-12-04", headers=alice_headers)
    assert empty_list.status_code == 200
    assert empty_list.json() == []
