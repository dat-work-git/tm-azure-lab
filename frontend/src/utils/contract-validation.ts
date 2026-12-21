import type { ContractPayload } from '@/services/real-api'

export type ContractField =
  | 'ownerUserId'
  | 'address'
  | 'closedDate'
  | 'cleanDate'
  | 'roomPrice'
  | 'depositType'
  | 'deposit'
  | 'contractDuration'
  | 'commission'
  | 'discountAmount'
  | 'source'
  | 'customerSupport'

export type ContractFieldErrors = Partial<Record<ContractField, string>>

export function validateContractPayload(payload: ContractPayload, existing?: Pick<ContractPayload, 'depositType' | 'deposit'>): ContractFieldErrors {
  const errors: ContractFieldErrors = {}
  if (!payload.address?.trim()) errors.address = 'Vui lòng nhập địa chỉ.'
  if (payload.roomPrice == null || !Number.isFinite(payload.roomPrice) || payload.roomPrice < 0) {
    errors.roomPrice = 'Giá phòng phải là số không âm.'
  }
  if (payload.commission == null || !Number.isFinite(payload.commission) || payload.commission < 0 || payload.commission > 100) {
    errors.commission = 'Hoa hồng phải nằm trong khoảng 0–100%.'
  }
  const discountAmount = payload.discountAmount ?? 0
  if (!Number.isFinite(discountAmount) || discountAmount < 0 || discountAmount > 9999999999999.99
      || Number(discountAmount.toFixed(2)) !== discountAmount) {
    errors.discountAmount = 'Chiết khấu phải là số tiền không âm, tối đa 2 chữ số thập phân.'
  }
  const unchangedLegacyDeposit = existing && existing.depositType === payload.depositType && existing.deposit === payload.deposit
  if (!unchangedLegacyDeposit && (payload.depositType !== 'MONTH' || ![1, 1.5].includes(payload.deposit))) {
    errors.deposit = 'Vui lòng chọn cọc 1 tháng hoặc 1,5 tháng.'
  }
  if (payload.contractDuration == null || !Number.isInteger(payload.contractDuration) || payload.contractDuration < 1) {
    errors.contractDuration = 'Thời hạn phải từ 1 tháng.'
  }
  return errors
}

function optionalText(value?: string | null): string | undefined {
  const normalized = value?.trim()
  return normalized || undefined
}

export function normalizeContractPayload(payload: ContractPayload): ContractPayload {
  return {
    ...payload,
    address: payload.address.trim(),
    discountAmount: payload.discountAmount ?? 0,
    source: optionalText(payload.source),
    customerSupport: optionalText(payload.customerSupport)
  }
}

export function hasContractFieldErrors(errors: ContractFieldErrors): boolean {
  return Object.keys(errors).length > 0
}
