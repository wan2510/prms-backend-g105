// This file was placed here by mistake and intentionally emptied.
// The real MilestoneRepository lives in package com.g105.prms_backend.repository.
// Safe to delete this file.
//
// GHI CHÚ (bất thường về cấu trúc package):
// File này nằm trong package DTO của phần planning nhưng lại mang tên một
// repository — đây là file đặt nhầm chỗ. Hiện tại nó KHÔNG khai báo package,
// KHÔNG khai báo interface/class nào, chỉ còn lại phần chú thích này, nên nó là
// một compilation unit rỗng: không sinh ra kiểu dữ liệu, không được Spring quét
// làm bean và không có tham chiếu nào trong mã nguồn trỏ tới nó.
//
// Repository thật đang được dùng cho ProjectMilestone là
// com.g105.prms_backend.repository.MilestoneRepository — PlanningService inject
// đúng interface đó để đọc/ghi cột mốc kế hoạch dự án.
//
// Giữ nguyên file ở đây (không di chuyển, không sửa) là chủ ý; việc dọn dẹp
// thuộc về một thay đổi cấu trúc riêng, không phải phạm vi của tài liệu hoá.
