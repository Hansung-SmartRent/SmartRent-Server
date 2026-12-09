-- 기자재 사양(화면 크기·무게·해상도 등). 관리자가 모델 추가·수정에서 적고, 상세 화면과 도우미가 등록된 값으로 보여 줍니다.
ALTER TABLE equipment_models ADD COLUMN spec VARCHAR(300) NULL AFTER purpose;
