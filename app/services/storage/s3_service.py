import boto3
from botocore.exceptions import ClientError


class S3Service:

    def __init__(self):
        self.bucket_name = "medicare-ai-data-storage"

        self.s3 = boto3.client(
            "s3",
            region_name="eu-north-1"
        )

    def upload_file(self, local_path: str, s3_key: str):
        self.s3.upload_file(
            local_path,
            self.bucket_name,
            s3_key
        )

    def download_file(self, s3_key: str, local_path: str):
        self.s3.download_file(
            self.bucket_name,
            s3_key,
            local_path
        )

    def list_files(self, prefix: str = ""):
        response = self.s3.list_objects_v2(
            Bucket=self.bucket_name,
            Prefix=prefix
        )

        return [
            obj["Key"]
            for obj in response.get("Contents", [])
        ]

    def delete_file(self, s3_key: str):
        self.s3.delete_object(
            Bucket=self.bucket_name,
            Key=s3_key
        )


    def file_exists(self, s3_key: str) -> bool:
        try:
            self.s3.head_object(
                Bucket=self.bucket_name,
                Key=s3_key
            )
            return True

        except ClientError as e:
            if e.response["Error"]["Code"] in ("404", "NoSuchKey", "NotFound"):
                return False
            raise