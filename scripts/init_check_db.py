"""新建独立验收库并打印 JDBC URL，不改写原数据库。"""
import os
from pathlib import Path
import secrets

import pymysql
from pymysql.constants import CLIENT


def create():
    database = "aiclm_check_" + secrets.token_hex(4)
    scripts = Path(__file__).resolve().parents[1] / "backend/src/main/resources/db"
    with pymysql.connect(host="127.0.0.1", user=os.getenv("DB_USERNAME", "root"),
                         password=os.environ["DB_PASSWORD"], charset="utf8mb4",
                         autocommit=True, client_flag=CLIENT.MULTI_STATEMENTS) as connection:
        with connection.cursor() as cursor:
            cursor.execute(f"CREATE DATABASE {database} CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci")
            for name in ("schema", "data", "data_legal"):
                sql = (scripts / f"{name}.sql").read_text(encoding="utf8")
                cursor.execute(sql.replace("ai_clm", database))
                while cursor.nextset():
                    pass
    print(f"jdbc:mysql://127.0.0.1:3306/{database}?characterEncoding=utf8&serverTimezone=Asia/Shanghai"
          "&allowPublicKeyRetrieval=true&useSSL=false")


if __name__ == "__main__":
    create()
