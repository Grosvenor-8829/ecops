package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.dto.UserAddressRequest;
import com.ecops.dto.UserAddressVO;
import com.ecops.entity.UserAddress;
import com.ecops.mapper.UserAddressMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 前台收货地址服务：按登录用户隔离，首个地址自动默认，事务内保证唯一默认。
 */
@Service
public class UserAddressService {

    private static final int MAX_ADDRESSES_PER_USER = 20;
    private static final int NAME_MAX_LENGTH = 50;
    private static final int PHONE_MAX_LENGTH = 20;
    private static final int ADDRESS_MAX_LENGTH = 255;
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    private final UserAddressMapper userAddressMapper;

    public UserAddressService(UserAddressMapper userAddressMapper) {
        this.userAddressMapper = userAddressMapper;
    }

    /**
     * 当前用户地址列表：默认地址优先，其次按最近更新倒序。
     */
    public List<UserAddressVO> listAddresses(Long userId) {
        validateUserId(userId);
        List<UserAddress> addresses = userAddressMapper.selectList(new LambdaQueryWrapper<UserAddress>()
                .eq(UserAddress::getUserId, userId)
                .eq(UserAddress::getIsDeleted, 0)
                .orderByDesc(UserAddress::getIsDefault)
                .orderByDesc(UserAddress::getUpdatedAt)
                .orderByDesc(UserAddress::getId));
        if (addresses == null || addresses.isEmpty()) {
            return List.of();
        }
        return addresses.stream().map(this::toVO).toList();
    }

    /**
     * 新增地址：首个地址自动设为默认；显式传 isDefault=1 时清空该用户其它默认。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createAddress(Long userId, UserAddressRequest request) {
        validateUserId(userId);
        ValidatedAddress input = validateRequest(request);
        Long count = userAddressMapper.selectCount(new LambdaQueryWrapper<UserAddress>()
                .eq(UserAddress::getUserId, userId)
                .eq(UserAddress::getIsDeleted, 0));
        long existing = count == null ? 0L : count;
        if (existing >= MAX_ADDRESSES_PER_USER) {
            throw new IllegalArgumentException("收货地址数量不能超过" + MAX_ADDRESSES_PER_USER + "个");
        }
        boolean makeDefault = Integer.valueOf(1).equals(request.getIsDefault()) || existing == 0;
        if (makeDefault) {
            clearDefault(userId);
        }

        UserAddress address = new UserAddress();
        address.setUserId(userId);
        address.setReceiverName(input.receiverName());
        address.setReceiverPhone(input.receiverPhone());
        address.setReceiverAddress(input.receiverAddress());
        address.setIsDefault(makeDefault ? 1 : 0);
        address.setCreatedBy(userId);
        address.setUpdatedBy(userId);
        address.setIsDeleted(0);
        userAddressMapper.insert(address);
        return address.getId();
    }

    /**
     * 编辑地址：必须归属当前用户。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateAddress(Long userId, Long id, UserAddressRequest request) {
        validateUserId(userId);
        ValidatedAddress input = validateRequest(request);
        UserAddress address = requireAddress(userId, id);
        if (request.getIsDefault() != null) {
            validateDefaultFlag(request.getIsDefault());
        }
        address.setReceiverName(input.receiverName());
        address.setReceiverPhone(input.receiverPhone());
        address.setReceiverAddress(input.receiverAddress());
        if (request.getIsDefault() != null) {
            if (Integer.valueOf(1).equals(request.getIsDefault())) {
                if (!Integer.valueOf(1).equals(address.getIsDefault())) {
                    clearDefault(userId);
                    address.setIsDefault(1);
                }
            } else {
                address.setIsDefault(0);
            }
        }
        address.setUpdatedBy(userId);
        userAddressMapper.updateById(address);
    }

    /**
     * 设为默认地址。
     */
    @Transactional(rollbackFor = Exception.class)
    public void setDefault(Long userId, Long id) {
        validateUserId(userId);
        UserAddress address = requireAddress(userId, id);
        if (Integer.valueOf(1).equals(address.getIsDefault())) {
            return;
        }
        clearDefault(userId);
        address.setIsDefault(1);
        address.setUpdatedBy(userId);
        userAddressMapper.updateById(address);
    }

    /**
     * 软删除地址；若删除的是默认地址且有剩余地址，则自动将最近更新的地址设为默认。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteAddress(Long userId, Long id) {
        validateUserId(userId);
        UserAddress address = requireAddress(userId, id);
        boolean wasDefault = Integer.valueOf(1).equals(address.getIsDefault());
        address.setIsDeleted(1);
        address.setUpdatedBy(userId);
        userAddressMapper.updateById(address);
        if (wasDefault) {
            List<UserAddress> remaining = userAddressMapper.selectList(new LambdaQueryWrapper<UserAddress>()
                    .eq(UserAddress::getUserId, userId)
                    .eq(UserAddress::getIsDeleted, 0)
                    .orderByDesc(UserAddress::getUpdatedAt)
                    .orderByDesc(UserAddress::getId)
                    .last("LIMIT 1"));
            if (remaining != null && !remaining.isEmpty()) {
                UserAddress next = remaining.get(0);
                next.setIsDefault(1);
                next.setUpdatedBy(userId);
                userAddressMapper.updateById(next);
            }
        }
    }

    private UserAddress requireAddress(Long userId, Long id) {
        if (id == null) {
            throw new IllegalArgumentException("地址ID不能为空");
        }
        UserAddress address = userAddressMapper.selectOne(new LambdaQueryWrapper<UserAddress>()
                .eq(UserAddress::getId, id)
                .eq(UserAddress::getUserId, userId)
                .eq(UserAddress::getIsDeleted, 0));
        if (address == null) {
            throw new ResourceNotFoundException("收货地址不存在：" + id);
        }
        return address;
    }

    private void clearDefault(Long userId) {
        userAddressMapper.update(null, new LambdaUpdateWrapper<UserAddress>()
                .eq(UserAddress::getUserId, userId)
                .eq(UserAddress::getIsDefault, 1)
                .eq(UserAddress::getIsDeleted, 0)
                .set(UserAddress::getIsDefault, 0));
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID不合法");
        }
    }

    private void validateDefaultFlag(Integer isDefault) {
        if (isDefault == null || (isDefault != 0 && isDefault != 1)) {
            throw new IllegalArgumentException("默认地址标记只能为 0 或 1");
        }
    }

    private ValidatedAddress validateRequest(UserAddressRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String receiverName = request.getReceiverName() == null ? "" : request.getReceiverName().trim();
        String receiverPhone = request.getReceiverPhone() == null ? "" : request.getReceiverPhone().trim();
        String receiverAddress = request.getReceiverAddress() == null ? "" : request.getReceiverAddress().trim();
        if (receiverName.isEmpty()) {
            throw new IllegalArgumentException("收货人姓名不能为空");
        }
        if (receiverName.length() > NAME_MAX_LENGTH) {
            throw new IllegalArgumentException("收货人姓名长度不能超过" + NAME_MAX_LENGTH);
        }
        if (receiverPhone.isEmpty()) {
            throw new IllegalArgumentException("收货人手机号不能为空");
        }
        if (receiverPhone.length() > PHONE_MAX_LENGTH || !PHONE_PATTERN.matcher(receiverPhone).matches()) {
            throw new IllegalArgumentException("请输入正确的 11 位手机号");
        }
        if (receiverAddress.isEmpty()) {
            throw new IllegalArgumentException("收货地址不能为空");
        }
        if (receiverAddress.length() > ADDRESS_MAX_LENGTH) {
            throw new IllegalArgumentException("收货地址长度不能超过" + ADDRESS_MAX_LENGTH);
        }
        if (request.getIsDefault() != null) {
            validateDefaultFlag(request.getIsDefault());
        }
        return new ValidatedAddress(receiverName, receiverPhone, receiverAddress);
    }

    private UserAddressVO toVO(UserAddress address) {
        UserAddressVO vo = new UserAddressVO();
        vo.setId(address.getId());
        vo.setReceiverName(address.getReceiverName());
        vo.setReceiverPhone(address.getReceiverPhone());
        vo.setReceiverAddress(address.getReceiverAddress());
        vo.setIsDefault(address.getIsDefault());
        vo.setCreatedAt(address.getCreatedAt());
        vo.setUpdatedAt(address.getUpdatedAt());
        return vo;
    }

    private record ValidatedAddress(String receiverName, String receiverPhone, String receiverAddress) {
    }
}
