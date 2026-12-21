import { afterEach, describe, expect, it, vi } from 'vitest'
import type { InternalAxiosRequestConfig } from 'axios'
import { apiClient } from '@/core/http/api-client'
import { realExportSchedules } from '@/services/real-api'

const originalAdapter = apiClient.defaults.adapter
const excelType = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'

afterEach(() => {
  apiClient.defaults.adapter = originalAdapter
})

describe('schedule Excel download', () => {
  it.each([3, undefined])('returns the raw Excel Blob for team %s without requiring a JSON envelope', async (teamId) => {
    const file = new Blob([new Uint8Array([0x50, 0x4b, 0x03, 0x04])], { type: excelType })
    const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => ({
      data: file,
      status: 200,
      statusText: 'OK',
      headers: { 'content-type': excelType },
      config
    }))
    apiClient.defaults.adapter = adapter

    const result = await realExportSchedules('2026-11-02', teamId)

    expect(result).toBe(file)
    expect(Array.from(new Uint8Array(await result.arrayBuffer()))).toEqual([0x50, 0x4b, 0x03, 0x04])
    expect(adapter).toHaveBeenCalledWith(expect.objectContaining({
      method: 'get',
      url: '/schedules/export',
      params: { weekStart: '2026-11-02', teamId },
      responseType: 'blob'
    }))
  })
})
