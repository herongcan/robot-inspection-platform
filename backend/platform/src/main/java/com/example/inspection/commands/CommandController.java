package com.example.inspection.commands;

import com.example.inspection.commands.dto.CommandVO;
import com.example.inspection.commands.dto.CreateCommandRequest;
import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import com.example.inspection.security.LoginUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/robots/{robotId}/commands")
@RequiredArgsConstructor
public class CommandController {

    private final CommandService commandService;

    @GetMapping
    @PreAuthorize("hasAuthority('robot:read')")
    public ApiResponse<PageResult<CommandVO>> list(
            @PathVariable Long robotId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(commandService.list(robotId, page, size, status));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('robot:command')")
    public ApiResponse<CommandVO> create(@PathVariable Long robotId,
                                         @Valid @RequestBody CreateCommandRequest request,
                                         @AuthenticationPrincipal LoginUser user) {
        return ApiResponse.ok(commandService.create(robotId, request, user));
    }
}
