package com.ecops.controller.portal;

import cn.dev33.satoken.stp.StpUtil;
import com.ecops.common.result.Result;
import com.ecops.dto.UserAddressRequest;
import com.ecops.dto.UserAddressVO;
import com.ecops.service.UserAddressService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 前台收货地址接口（需登录，用户 ID 从 Sa-Token 获取，仅可操作本人地址）。
 */
@RestController
@RequestMapping("/api/portal/addresses")
public class PortalAddressController {

    private final UserAddressService userAddressService;

    public PortalAddressController(UserAddressService userAddressService) {
        this.userAddressService = userAddressService;
    }

    @GetMapping
    public Result<List<UserAddressVO>> list() {
        return Result.success(userAddressService.listAddresses(currentUserId()));
    }

    @PostMapping
    public Result<Long> create(@RequestBody UserAddressRequest request) {
        return Result.success(userAddressService.createAddress(currentUserId(), request));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody UserAddressRequest request) {
        userAddressService.updateAddress(currentUserId(), id, request);
        return Result.success();
    }

    @PutMapping("/{id}/default")
    public Result<Void> setDefault(@PathVariable Long id) {
        userAddressService.setDefault(currentUserId(), id);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        userAddressService.deleteAddress(currentUserId(), id);
        return Result.success();
    }

    private Long currentUserId() {
        return StpUtil.getLoginIdAsLong();
    }
}
