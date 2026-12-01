package com.limecoding.llmrouter.api;

import com.limecoding.llmrouter.account.InitialAccountCommand;
import com.limecoding.llmrouter.account.InitialAccountService;
import com.limecoding.llmrouter.api.dto.setup.SetupRequest;
import com.limecoding.llmrouter.api.dto.setup.SetupStatusResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/setup")
public class SetupController {

    private final InitialAccountService initialAccountService;

    public SetupController(InitialAccountService initialAccountService) {
        this.initialAccountService = initialAccountService;
    }

    @GetMapping
    public ResponseEntity<SetupStatusResponse> getSetupStatus() {
        log.info("초기화 상태 조회");
        boolean initialized = initialAccountService.isInitialized();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new SetupStatusResponse(initialized));
    }

    @PostMapping
    public ResponseEntity<Void> initialize(@RequestBody SetupRequest request) {

        InitialAccountCommand initialAccountCommand
                = new InitialAccountCommand(request.password());

        initialAccountService.initialize(initialAccountCommand);

        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }
}
