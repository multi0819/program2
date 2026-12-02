# 주가 감시 알림

별도 Android 앱. 기존 FacilityReport 프로젝트 파일은 변경하지 않습니다.

GitHub Actions가 debug APK를 빌드해 `price-watch-debug-apk` artifact로 업로드합니다.

주의: 비공식 Naver Finance endpoints를 사용하며 실제 데이터 응답/장기 백그라운드 감시는 검증이 필요합니다. 현재 알림 확인은 앱 실행 중 60초 주기입니다.
