# Panorama Capture

Minecraft `26.2`용 Fabric 클라이언트 파노라마 촬영 모드입니다. 360도·180도 등거리 원통형 이미지, 촬영 메타데이터, 경로 기반 순차 촬영, 중단 지점 재개를 지원합니다.

## 주요 기능

- 수평 고정 360도·180도 파노라마와 PNG·JPG 출력
- 지점 기록, PASS 지점, 선택 지점·최근접 지점·저장 진행부터 경로 촬영
- 전 방향 청크 범위와 렌더러 안정 상태를 확인하는 장면 준비 절차
- 셰이더팩 후처리 히스토리를 위한 촬영 후 안정화 옵션
- 지도 서비스용 스키마 2 메타데이터와 품질 진단 필드

상세한 사용법과 메타데이터 계약은 [panorama.md](panorama.md)를 참조하십시오.

## 요구 사항

- Minecraft `26.2`
- Fabric Loader `0.19.3` 이상
- Fabric API `0.156.0+26.2` 이상
- Java `25` 이상

이 모드는 클라이언트 전용입니다. 자동 이동은 서버에서 허용되는 위치 이동 명령과 권한에 영향을 받습니다.

이 프로젝트는 비공식 커뮤니티 모드이며 Mojang Studios, Microsoft,
FabricMC 또는 Gradle과 제휴하거나 이들의 승인·후원을 받지 않았습니다.

## 빌드

Windows:

```powershell
.\gradlew.bat clean build --no-daemon
```

macOS/Linux:

```sh
sh ./gradlew clean build --no-daemon
```

완성된 모드 파일은 `build/libs/panorama-capture-0.2.6.jar`입니다. `-sources.jar`는 설치 파일이 아닙니다.

## 개인정보 및 공개 전 검수

모드는 촬영 결과를 외부로 자동 전송하지 않습니다. 다만 이미지와 JSON에는 서버 식별자, 정밀 좌표, 차원, 촬영 시각, 경로 정보가 포함될 수 있습니다. 공개하거나 버그 신고에 첨부하기 전에 이미지, JSON, 경로 파일, 로그에서 서버 전용 정보와 개인 식별 정보를 제거하십시오.

보안 문제는 [SECURITY.md](SECURITY.md)의 비공개 신고 절차를 따르십시오.

## 라이선스

Copyright (c) 2026 PLAYCITY. All rights reserved. 프로젝트 고유 코드와
에셋의 공개 열람은 사용·복제·수정·배포 권한을 부여하지 않습니다.
자세한 조건은 [LICENSE](LICENSE), 제3자 구성요소의 조건은
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)를 참조하십시오.
