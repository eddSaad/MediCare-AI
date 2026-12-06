from app.services.storage.s3_service import S3Service

s3 = S3Service()


# Download
s3.delete_file(
    "data/raw/2021-2023/DEMO_L.xpt"
)