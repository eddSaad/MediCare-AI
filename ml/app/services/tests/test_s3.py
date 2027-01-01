import pytest
from botocore.exceptions import ClientError

from app.services.storage import s3_service


BUCKET = "medicare-ai-data-storage"


class FakeS3Client:
    """Keeps objects in memory: these tests never reach AWS."""

    def __init__(self, keys=()):
        self.keys = set(keys)
        self.calls = []
        self.head_error = "404"

    def upload_file(self, local_path, bucket, key):
        self.calls.append(("upload", local_path, bucket, key))
        self.keys.add(key)

    def download_file(self, bucket, key, local_path):
        self.calls.append(("download", bucket, key, local_path))

    def list_objects_v2(self, Bucket, Prefix):
        found = sorted(key for key in self.keys if key.startswith(Prefix))
        return {"Contents": [{"Key": key} for key in found]} if found else {}

    def delete_object(self, Bucket, Key):
        self.calls.append(("delete", Bucket, Key))
        self.keys.discard(Key)

    def head_object(self, Bucket, Key):
        if Key not in self.keys:
            raise ClientError({"Error": {"Code": self.head_error}}, "HeadObject")


@pytest.fixture
def fake(monkeypatch):
    client = FakeS3Client(["raw/a.xpt", "raw/b.xpt", "processed/c.csv"])
    monkeypatch.setattr(s3_service.boto3, "client", lambda *args, **kwargs: client)
    return client


def test_upload_and_download(fake):
    s3 = s3_service.S3Service()

    s3.upload_file("local.csv", "processed/new.csv")
    s3.download_file("raw/a.xpt", "copy.xpt")

    assert fake.calls == [
        ("upload", "local.csv", BUCKET, "processed/new.csv"),
        ("download", BUCKET, "raw/a.xpt", "copy.xpt")
    ]


def test_list_files(fake):
    s3 = s3_service.S3Service()

    assert s3.list_files("raw/") == ["raw/a.xpt", "raw/b.xpt"]
    assert s3.list_files("missing/") == []


def test_delete_only_the_given_key(fake):
    s3_service.S3Service().delete_file("raw/a.xpt")

    assert fake.calls == [("delete", BUCKET, "raw/a.xpt")]
    assert fake.keys == {"raw/b.xpt", "processed/c.csv"}


def test_file_exists(fake):
    s3 = s3_service.S3Service()

    assert s3.file_exists("raw/a.xpt") is True
    assert s3.file_exists("raw/missing.xpt") is False


def test_file_exists_does_not_hide_access_errors(fake):
    fake.head_error = "403"

    with pytest.raises(ClientError):
        s3_service.S3Service().file_exists("raw/missing.xpt")
