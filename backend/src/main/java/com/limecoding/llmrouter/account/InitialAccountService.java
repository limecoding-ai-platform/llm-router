package com.limecoding.llmrouter.account;

import org.springframework.stereotype.Service;

/**
 * 초기 계정 저장을 담당하는 내부 서비스의 계약이다.
 * 설정 코드 검증과 비밀번호 해싱은 이 서비스를 호출하기 전에 수행한다.
 * 테스트 우선 작성 단계이며 실제 동작은 아직 구현하지 않았다.
 */
@Service
public class InitialAccountService {
    public boolean isInitialized() {
        throw new UnsupportedOperationException("초기 설정 여부 조회는 아직 구현하지 않았습니다.");
    }

    public void initialize(InitialAccountCommand command) {
        throw new UnsupportedOperationException("초기 계정 구성은 아직 구현하지 않았습니다.");
    }
}
