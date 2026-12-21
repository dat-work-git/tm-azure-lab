import { describe, expect, it } from 'vitest'
import { createContract, cancelContract, getDashboard, mockLogin, mockLogout, listContracts } from '@/mocks/api'

describe('mock API role scope', () => {
  it('returns all contracts for admin and only own contracts for member', async () => {
    await mockLogin('admin.demo', 'Demo@12345')
    const allContracts = await listContracts()
    expect(allContracts.length).toBeGreaterThan(1)

    await mockLogin('member.team1', 'Demo@12345')
    const ownContracts = await listContracts()
    expect(ownContracts.every((contract) => contract.ownerUserId === 111)).toBe(true)
    await mockLogout()
  })

  it('scopes leader dashboard to one team', async () => {
    await mockLogin('leader.team1', 'Demo@12345')
    const dashboard = await getDashboard()
    expect(dashboard.teamPerformance.every((item) => item.team.id === 1)).toBe(true)
    expect(dashboard.activeContracts).toBeGreaterThanOrEqual(dashboard.contractsInPeriod)
    await mockLogout()
  })

  it('keeps contract mutations inside the mock repository', async () => {
    await mockLogin('member.team1', 'Demo@12345')
    const contract = await createContract({ address: 'Mock mutation address', closedDate: null, roomPrice: 1000000, depositType: 'MONTH', deposit: 1, contractDuration: 12, commission: 10, discountAmount: 0 })
    expect(contract.ownerUserId).toBe(111)
    expect((await cancelContract(contract.id)).status).toBe('CANCELLED')
    await mockLogout()
  })
})
